package sn.kora.transfers.settlement.application;

import java.time.Instant;

import sn.kora.transfers.shared.Money;

/**
 * Résultat d'une passe de réconciliation et contrôle du compte de transit (ADR-0003) : son solde doit être
 * égal au total des ordres en attente de résultat. Un écart transitoire est possible pendant qu'un événement
 * de capture ou de règlement est en cours de traitement.
 *
 * @param checked ordres interrogés auprès du rail
 * @param stillOpen ordres toujours sans résultat définitif après la passe
 */
public record ReconciliationReport(
    Instant ranAt,
    int checked,
    int settled,
    int failed,
    int stillOpen,
    Money transitBalance,
    Money openOrdersTotal) {

  public Money difference() {
    return transitBalance.minus(openOrdersTotal);
  }
}
