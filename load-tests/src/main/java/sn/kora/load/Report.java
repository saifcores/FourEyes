package sn.kora.load;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rapport Markdown du run : indicateurs de l'étude de cas, puis le détail utile
 * pour les expliquer.
 */
record Report(String markdown, boolean allTargetsMet) {

  private record Row(String name, String measure, String target, boolean met) {
  }

  static Report render(
      String runId, LoadConfig config, List<TrafficPlan.Planned> plans, LoadTest.Outcome outcome,
      Validators.Counters decisions, Audit.Indicators indicators, Map<String, Object> railBefore,
      Map<String, Object> railAfter) {
    var railSettled = number(railAfter, "settledAmountXof") - number(railBefore, "settledAmountXof");
    var railDuplicates = number(railAfter, "duplicates") - number(railBefore, "duplicates");
    var transitGap = indicators.transitBalanceXof() - indicators.openOrdersXof();
    var railGap = railSettled - indicators.settledXof();

    var forbidden = indicators.forbiddenTransitions() + indicators.brokenChains();
    var selfApproved = indicators.approvedByMaker() + decisions.selfApprovalsAccepted();
    var moneyIssues = indicators.ledgerMismatches() + indicators.holdMismatches() + indicators.accountMismatches()
        + outcome.keyCollisions() + railDuplicates + (transitGap == 0 ? 0 : 1) + (railGap == 0 ? 0 : 1);

    var rows = List.of(
        new Row("Virements terminés (état final)", "%d / %d".formatted(
            indicators.transfers() - indicators.notFinished(), indicators.transfers()), "100 %",
            indicators.notFinished() == 0),
        new Row("Transitions interdites exécutées", Long.toString(forbidden), "0", forbidden == 0),
        new Row("Virements approuvés par leur initiateur", Long.toString(selfApproved), "0", selfApproved == 0),
        new Row("Doubles débits ou écarts non expliqués", Long.toString(moneyIssues), "0", moneyIssues == 0),
        new Row("Taux de traitement automatique", percent(indicators.automaticRate()), "≥ 80 %",
            indicators.automaticRate() >= 0.80),
        new Row("Délai médian sans validation humaine", seconds(indicators.medianAutoSeconds()), "< 5 s",
            indicators.medianAutoSeconds() < 5));

    var md = new StringBuilder();
    md.append("# Test de charge — ").append(runId).append("\n\n");
    md.append("%d virements demandés, %d en parallèle, graine %d. Soumission en %s, état final atteint en %s.\n\n"
        .formatted(plans.size(), config.concurrency(), config.seed(), human(outcome.submissionPhase()),
            human(outcome.total())));
    md.append("## Indicateurs\n\n| Indicateur | Mesure | Cible | Résultat |\n| --- | --- | --- | --- |\n");
    for (var row : rows) {
      md.append("| %s | %s | %s | %s |\n".formatted(row.name(), row.measure(), row.target(), row.met() ? "OK" : "KO"));
    }

    md.append("\n## Contrôles d'intégrité\n\n| Contrôle | Écarts |\n| --- | --- |\n");
    md.append("| Transitions hors de la table autorisée | %d |\n".formatted(indicators.forbiddenTransitions()));
    md.append(
        "| Chaînes de transitions incohérentes avec l'état courant | %d |\n".formatted(indicators.brokenChains()));
    md.append("| Écritures du ledger incohérentes avec l'état final | %d |\n".formatted(indicators.ledgerMismatches()));
    md.append("| Holds incohérents avec l'état final | %d |\n".formatted(indicators.holdMismatches()));
    md.append("| Comptes dont le solde ne correspond pas aux virements réglés | %d |\n"
        .formatted(indicators.accountMismatches()));
    md.append("| Clés d'idempotence ayant produit plusieurs virements | %d |\n".formatted(outcome.keyCollisions()));
    md.append("| Ordres renvoyés au rail | %d |\n".formatted(railDuplicates));
    md.append("| Compte de transit − ordres ouverts (XOF) | %s |\n".formatted(xof(transitGap)));
    md.append("| Montant réglé par le rail − montant réglé par la banque (XOF) | %s |\n".formatted(xof(railGap)));

    md.append("\n## Volumes\n\n");
    md.append("- Requêtes de création : %d, dont %d renvois avec la même clé ; %d erreurs.\n"
        .formatted(outcome.sent() + outcome.resent(), outcome.resent(), outcome.httpErrors()));
    md.append("- Virements créés : %d ; traités sans intervention humaine : %d.\n"
        .formatted(indicators.transfers(), indicators.automatic()));
    md.append("- Montant réglé : %s XOF.\n".formatted(xof(indicators.settledXof())));
    md.append("- Délai soumission → règlement des virements automatiques : médiane %s, 95e centile %s.\n"
        .formatted(seconds(indicators.medianAutoSeconds()), seconds(indicators.p95AutoSeconds())));
    md.append("- Décisions humaines simulées : %d approbations, %d rejets, %d alertes levées, %d alertes confirmées ; "
        .formatted(decisions.approved(), decisions.rejected(), decisions.cleared(), decisions.confirmed()));
    md.append(
        "%d décisions refusées car la demande n'était plus en attente.\n".formatted(decisions.decisionConflicts()));
    md.append("- Tentatives d'auto-validation : %d, toutes refusées : %s. Tentatives refusées journalisées : %d.\n"
        .formatted(decisions.selfApprovalAttempts(), decisions.selfApprovalsAccepted() == 0 ? "oui" : "non",
            indicators.refusedAttempts()));

    md.append("\n## Répartition\n\n| Catégorie générée | Virements |\n| --- | --- |\n");
    var categories = new EnumMap<TrafficPlan.Category, Long>(TrafficPlan.Category.class);
    plans.forEach(plan -> categories.merge(plan.category(), 1L, Long::sum));
    categories.forEach((category, count) -> md.append("| %s | %d |\n".formatted(category, count)));
    md.append("\n| État final | Virements |\n| --- | --- |\n");
    indicators.byStatus().forEach((status, count) -> md.append("| %s | %d |\n".formatted(status, count)));
    if (!indicators.byRejectionReason().isEmpty()) {
      md.append("\n| Motif de rejet | Virements |\n| --- | --- |\n");
      indicators.byRejectionReason().forEach((reason, count) -> md.append("| %s | %d |\n".formatted(reason, count)));
    }
    return new Report(md.toString(), rows.stream().allMatch(Row::met));
  }

  private static long number(Map<String, Object> map, String key) {
    return map.get(key) instanceof Number value ? value.longValue() : 0;
  }

  private static String percent(double rate) {
    return String.format(Locale.FRANCE, "%.1f %%", rate * 100);
  }

  private static String seconds(double value) {
    return String.format(Locale.FRANCE, "%.2f s", value);
  }

  private static String xof(long amount) {
    return String.format(Locale.FRANCE, "%,d", amount).replace('\u202f', ' ').replace('\u00a0', ' ');
  }

  private static String human(java.time.Duration duration) {
    return "%d min %02d s".formatted(duration.toMinutes(), duration.toSecondsPart());
  }
}
