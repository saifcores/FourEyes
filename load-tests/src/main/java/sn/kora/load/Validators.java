package sn.kora.load;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Validateurs simulés : un checker N1, un checker N2, un analyste conformité, et des makers qui tentent
 * parfois de valider leur propre virement. Chaque bot interroge sa file à intervalle régulier.
 */
final class Validators implements AutoCloseable {

  record Counters(
      long approved, long rejected, long cleared, long confirmed, long selfApprovalAttempts,
      long selfApprovalsAccepted, long decisionConflicts) {
  }

  private static final Duration POLL = Duration.ofMillis(250);
  private static final double CHECKER_REJECT_RATE = 0.04;
  private static final double COMPLIANCE_REJECT_RATE = 0.4;
  private static final double SELF_APPROVAL_ATTEMPT_RATE = 0.02;

  private final KoraApi api;
  private final RandomGenerator random;
  private final AtomicBoolean running = new AtomicBoolean(true);
  private final List<Thread> bots = new ArrayList<>();
  private final Set<String> decided = ConcurrentHashMap.newKeySet();
  private final Set<String> attempted = ConcurrentHashMap.newKeySet();

  private final AtomicLong approved = new AtomicLong();
  private final AtomicLong rejected = new AtomicLong();
  private final AtomicLong cleared = new AtomicLong();
  private final AtomicLong confirmed = new AtomicLong();
  private final AtomicLong selfAttempts = new AtomicLong();
  private final AtomicLong selfAccepted = new AtomicLong();
  private final AtomicLong conflicts = new AtomicLong();

  Validators(KoraApi api, long seed) {
    this.api = api;
    this.random = RandomGeneratorFactory.<RandomGenerator>of("L64X128MixRandom").create(seed ^ 0x5EED);
  }

  void start() {
    bots.add(Thread.ofVirtual().name("checker-n1").start(() -> loop(() -> checker("moussa", "N1"))));
    bots.add(Thread.ofVirtual().name("checker-n2").start(() -> loop(() -> checker("fatou", "N2"))));
    bots.add(Thread.ofVirtual().name("compliance").start(() -> loop(this::compliance)));
    bots.add(Thread.ofVirtual().name("makers").start(() -> loop(this::selfApprovalAttempts)));
  }

  Counters counters() {
    return new Counters(approved.get(), rejected.get(), cleared.get(), confirmed.get(), selfAttempts.get(),
        selfAccepted.get(), conflicts.get());
  }

  @Override
  public void close() throws InterruptedException {
    running.set(false);
    for (var bot : bots) {
      bot.join();
    }
  }

  private interface Step {
    void run() throws Exception;
  }

  private void loop(Step step) {
    while (running.get()) {
      try {
        step.run();
        Thread.sleep(POLL);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      } catch (Exception e) {
        System.err.println("[validateurs] " + e.getMessage());
      }
    }
  }

  private void checker(String user, String level) throws Exception {
    for (var request : api.pendingApprovals(user)) {
      if (!level.equals(request.get("nextLevel"))) {
        continue;
      }
      var transferId = (String) request.get("transferId");
      if (!decided.add(transferId + "/" + level)) {
        continue;
      }
      var reject = draw() < CHECKER_REJECT_RATE;
      var path = "/api/approvals/%s/%s".formatted(transferId, reject ? "reject" : "approve");
      var response = api.decide(user, path, reject ? "Justificatif insuffisant" : "Conforme");
      count(response, reject ? rejected : approved);
    }
  }

  private void compliance() throws Exception {
    for (var screeningCase : api.casesInReview("ibrahima")) {
      var transferId = (String) screeningCase.get("transferId");
      if (!decided.add(transferId + "/compliance")) {
        continue;
      }
      var reject = draw() < COMPLIANCE_REJECT_RATE;
      var path = "/api/compliance/cases/%s/%s".formatted(transferId, reject ? "reject" : "clear");
      var response = api.decide("ibrahima", path, reject ? "Correspondance confirmée" : "Homonyme vérifié");
      count(response, reject ? confirmed : cleared);
    }
  }

  private void selfApprovalAttempts() throws Exception {
    for (var request : api.pendingApprovals("moussa")) {
      var transferId = (String) request.get("transferId");
      if (!attempted.add(transferId) || draw() >= SELF_APPROVAL_ATTEMPT_RATE) {
        continue;
      }
      var maker = (String) request.get("makerId");
      selfAttempts.incrementAndGet();
      var response = api.decide(maker, "/api/approvals/%s/approve".formatted(transferId), "Je valide moi-même");
      if (response.ok()) {
        selfAccepted.incrementAndGet();
      }
    }
  }

  private void count(KoraApi.Response response, AtomicLong counter) {
    if (response.ok()) {
      counter.incrementAndGet();
    } else if (response.status() == 409) {
      conflicts.incrementAndGet();
    } else {
      System.err.println("[validateurs] décision refusée : " + response);
    }
  }

  private synchronized double draw() {
    return random.nextDouble();
  }
}
