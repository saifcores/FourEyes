package sn.kora.rail;

import java.time.Instant;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.random.RandomGenerator;

import org.springframework.stereotype.Component;

/**
 * Registre des ordres reçus, dédupliqués par {@code orderId} : un ordre renvoyé reçoit la réponse du premier
 * envoi et n'est jamais réglé deux fois.
 *
 * <p>Déclencheurs déterministes dans la destination : {@code CLOSED} (rejet), {@code SLOW} (réglé, réponse
 * tardive), {@code LOST} (jamais enregistré). Sinon, tirage selon {@link RailProperties}.
 */
@Component
class PaymentRegistry {

  enum Behavior {
    SETTLE,
    REJECT,
    SLOW,
    LOST
  }

  enum Status {
    SETTLED,
    REJECTED
  }

  record PaymentRequest(
      UUID orderId, UUID transferId, String debtorAccount, String beneficiaryName, String destination,
      long amountXof, String channel) {
  }

  record Payment(UUID orderId, UUID transferId, long amountXof, String channel, Status status, String reason,
                 Instant receivedAt) {
  }

  record Receipt(Payment payment, Behavior behavior, boolean duplicate) {
  }

  record Stats(long received, long duplicates, long lost, Map<Status, Long> byStatus, long settledAmountXof) {
  }

  private final Map<UUID, Payment> payments = new ConcurrentHashMap<>();
  private final AtomicLong duplicates = new AtomicLong();
  private final AtomicLong lost = new AtomicLong();
  private final RailProperties properties;
  private final RandomGenerator random;

  PaymentRegistry(RailProperties properties, RandomGenerator random) {
    this.properties = properties;
    this.random = random;
  }

  Receipt receive(PaymentRequest request) {
    var existing = payments.get(request.orderId());
    if (existing != null) {
      duplicates.incrementAndGet();
      return new Receipt(existing, Behavior.SETTLE, true);
    }
    var behavior = behaviorFor(request);
    if (behavior == Behavior.LOST) {
      lost.incrementAndGet();
      return new Receipt(null, behavior, false);
    }
    var candidate = behavior == Behavior.REJECT
        ? payment(request, Status.REJECTED, rejectionReason(request))
        : payment(request, Status.SETTLED, null);
    var stored = payments.putIfAbsent(request.orderId(), candidate);
    if (stored != null) {
      duplicates.incrementAndGet();
      return new Receipt(stored, Behavior.SETTLE, true);
    }
    return new Receipt(candidate, behavior, false);
  }

  Optional<Payment> find(UUID orderId) {
    return Optional.ofNullable(payments.get(orderId));
  }

  Stats stats() {
    var byStatus = new EnumMap<Status, Long>(Status.class);
    var settledAmount = 0L;
    for (var payment : payments.values()) {
      byStatus.merge(payment.status(), 1L, Long::sum);
      if (payment.status() == Status.SETTLED) {
        settledAmount += payment.amountXof();
      }
    }
    return new Stats(payments.size(), duplicates.get(), lost.get(), byStatus, settledAmount);
  }

  private Behavior behaviorFor(PaymentRequest request) {
    var destination = request.destination().toUpperCase(Locale.ROOT);
    if (destination.contains("CLOSED")) {
      return Behavior.REJECT;
    }
    if (destination.contains("SLOW")) {
      return Behavior.SLOW;
    }
    if (destination.contains("LOST")) {
      return Behavior.LOST;
    }
    var draw = random.nextDouble();
    if (draw < properties.lossRate()) {
      return Behavior.LOST;
    }
    if (draw < properties.lossRate() + properties.slowRate()) {
      return Behavior.SLOW;
    }
    if (draw < properties.lossRate() + properties.slowRate() + properties.rejectRate()) {
      return Behavior.REJECT;
    }
    return Behavior.SETTLE;
  }

  private static String rejectionReason(PaymentRequest request) {
    if (request.destination().toUpperCase(Locale.ROOT).contains("CLOSED")) {
      return "ACCOUNT_CLOSED";
    }
    return "MOBILE_MONEY".equals(request.channel()) ? "WALLET_LIMIT_EXCEEDED" : "BENEFICIARY_ACCOUNT_CLOSED";
  }

  private Payment payment(PaymentRequest request, Status status, String reason) {
    return new Payment(
        request.orderId(), request.transferId(), request.amountXof(), request.channel(), status, reason,
        Instant.now());
  }
}
