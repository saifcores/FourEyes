package sn.kora.load;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Test de charge : crée la population, envoie le mélange de virements avec des validateurs simulés, attend
 * que tous les virements soient dans un état final, puis audite les indicateurs. Code de sortie 1 si une
 * cible n'est pas atteinte.
 */
public final class LoadTest {

  record Outcome(
      long sent, long resent, long httpErrors, long keyCollisions, Duration submissionPhase, Duration total) {
  }

  private static final int MAX_ATTEMPTS = 3;

  private LoadTest() {
  }

  public static void main(String[] args) throws Exception {
    var config = LoadConfig.fromEnvironment(System.getenv());
    var runId = "load-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC).format(Instant.now());
    var api = new KoraApi(config.apiUrl(), config.railUrl());

    log("Run %s : %d virements, %d en parallèle, graine %d", runId, config.transfers(), config.concurrency(),
        config.seed());
    api.awaitHealthy(Duration.ofMinutes(3));
    var population = Population.create(api);
    log("Population créée : %d makers, %d comptes", population.makers().size(),
        population.makers().stream().mapToInt(m -> m.richAccounts().size() + m.kycOneAccounts().size()
            + m.poorAccounts().size()).sum());
    var plans = TrafficPlan.generate(population, config.transfers(), config.seed(), runId);
    var railBefore = api.railStats();

    var start = Instant.now();
    Outcome outcome;
    Validators.Counters decisions;
    try (var validators = new Validators(api, config.seed()); var audit = new Audit(config, runId)) {
      validators.start();
      var submission = submit(api, plans, config.concurrency());
      var submittedAt = Instant.now();
      log("Soumission terminée en %s ; attente des états finaux", human(Duration.between(start, submittedAt)));
      drain(api, audit, config.drainTimeout());
      validators.close();
      decisions = validators.counters();
      outcome = new Outcome(submission[0], submission[1], submission[2], submission[3],
          Duration.between(start, submittedAt), Duration.between(start, Instant.now()));

      var indicators = audit.indicators();
      var railAfter = api.railStats();
      var report = Report.render(runId, config, plans, outcome, decisions, indicators, railBefore, railAfter);
      Files.createDirectories(config.reportDir());
      var file = config.reportDir().resolve(runId + ".md");
      Files.writeString(file, report.markdown());
      System.out.println();
      System.out.println(report.markdown());
      log("Rapport écrit dans %s", file.toAbsolutePath());
      System.exit(report.allTargetsMet() ? 0 : 1);
    }
  }

  /** Renvoie {envoyés, renvois même clé, erreurs HTTP, clés renvoyant un autre virement}. */
  private static long[] submit(KoraApi api, List<TrafficPlan.Planned> plans, int concurrency)
      throws InterruptedException {
    var sent = new AtomicLong();
    var resent = new AtomicLong();
    var errors = new AtomicLong();
    var collisions = new AtomicLong();
    var idsByKey = new ConcurrentHashMap<String, String>();
    var permits = new Semaphore(concurrency);
    var progress = new AtomicLong();
    try (var executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (var plan : plans) {
        permits.acquire();
        executor.submit(() -> {
          try {
            var beneficiary = beneficiaryFor(api, plan);
            var copies = new ArrayList<Thread>();
            for (var copy = 0; copy <= plan.duplicates(); copy++) {
              var isResend = copy > 0;
              copies.add(Thread.ofVirtual().start(() -> {
                var id = sendWithRetry(api, plan, beneficiary, errors);
                (isResend ? resent : sent).incrementAndGet();
                if (id != null && !id.equals(idsByKey.computeIfAbsent(plan.key(), key -> id))) {
                  collisions.incrementAndGet();
                }
              }));
            }
            for (var thread : copies) {
              thread.join();
            }
            var done = progress.incrementAndGet();
            if (done % 1000 == 0) {
              log("%d virements envoyés", done);
            }
          } catch (Exception e) {
            errors.incrementAndGet();
            System.err.println("[trafic] " + e.getMessage());
          } finally {
            permits.release();
          }
          return null;
        });
      }
    }
    return new long[] {sent.get(), resent.get(), errors.get(), collisions.get()};
  }

  private static Population.Beneficiary beneficiaryFor(KoraApi api, TrafficPlan.Planned plan)
      throws IOException, InterruptedException {
    if (plan.freshBeneficiaryName() == null) {
      return plan.beneficiary();
    }
    var created = api.registerBeneficiary(
        plan.maker(), plan.freshBeneficiaryName(), "SN-BOAS-%06d".formatted(plan.index()), "INTERBANK");
    if (!created.ok()) {
      throw new IllegalStateException("Bénéficiaire non créé : " + created);
    }
    return new Population.Beneficiary(created.field("id"), plan.freshBeneficiaryName(), "INTERBANK");
  }

  /** Les erreurs réseau et 5xx sont renvoyées avec la même clé : l'idempotence garantit un seul virement. */
  private static String sendWithRetry(
      KoraApi api, TrafficPlan.Planned plan, Population.Beneficiary beneficiary, AtomicLong errors) {
    for (var attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        var response = api.createTransfer(
            plan.maker(), plan.key(), plan.account(), beneficiary.id(), plan.amountXof(), beneficiary.channel());
        if (response.ok()) {
          return response.field("id");
        }
        if (response.status() < 500) {
          errors.incrementAndGet();
          System.err.println("[trafic] refus HTTP %d pour %s : %s".formatted(
              response.status(), plan.key(), response.body()));
          return null;
        }
      } catch (IOException e) {
        System.err.println("[trafic] " + plan.key() + " tentative " + attempt + " : " + e.getMessage());
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return null;
      }
    }
    errors.incrementAndGet();
    return null;
  }

  private static void drain(KoraApi api, Audit audit, Duration timeout) throws Exception {
    var deadline = Instant.now().plus(timeout);
    var lastReconciliation = Instant.EPOCH;
    while (Instant.now().isBefore(deadline)) {
      var remaining = audit.notFinished();
      if (remaining == 0) {
        return;
      }
      if (Duration.between(lastReconciliation, Instant.now()).compareTo(Duration.ofSeconds(15)) > 0) {
        log("%d virements pas encore dans un état final ; réconciliation", remaining);
        api.reconcile();
        lastReconciliation = Instant.now();
      }
      Thread.sleep(1_000);
    }
    log("Délai d'attente dépassé : %d virements non terminés", audit.notFinished());
  }

  private static String human(Duration duration) {
    return "%d min %02d s".formatted(duration.toMinutes(), duration.toSecondsPart());
  }

  static void log(String format, Object... args) {
    System.out.printf("%s  %s%n", DateTimeFormatter.ISO_LOCAL_TIME.withZone(ZoneOffset.UTC).format(Instant.now()),
        format.formatted(args));
  }
}
