package sn.kora.transfers.settlement.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import sn.kora.transfers.events.PaymentFailed;
import sn.kora.transfers.events.PaymentOrderSent;
import sn.kora.transfers.events.PaymentSettled;
import sn.kora.transfers.events.PaymentUnknown;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

/**
 * Ordre de paiement envoyé au rail : un seul par virement, jamais renvoyé (ADR-0006).
 * Un résultat définitif ({@code SETTLED}, {@code FAILED}) n'est jamais remis en cause.
 */
public final class PaymentOrder {

  public static final String NOT_RECEIVED_BY_RAIL = "NOT_RECEIVED_BY_RAIL";

  private final UUID id;
  private final TransferId transferId;
  private final AccountNumber debtorAccount;
  private final String beneficiaryName;
  private final String destination;
  private final Money amount;
  private final PaymentChannel channel;
  private final Instant sentAt;
  private OrderStatus status;
  private String failureReason;
  private boolean resolvedByReconciliation;
  private Instant resolvedAt;

  private final List<DomainEvent> events = new ArrayList<>();

  private PaymentOrder(
      UUID id, TransferId transferId, AccountNumber debtorAccount, String beneficiaryName, String destination,
      Money amount, PaymentChannel channel, Instant sentAt, OrderStatus status, String failureReason,
      boolean resolvedByReconciliation, Instant resolvedAt) {
    this.id = Objects.requireNonNull(id);
    this.transferId = Objects.requireNonNull(transferId);
    this.debtorAccount = Objects.requireNonNull(debtorAccount);
    this.beneficiaryName = Objects.requireNonNull(beneficiaryName);
    this.destination = Objects.requireNonNull(destination);
    this.amount = Objects.requireNonNull(amount).requirePositive();
    this.channel = Objects.requireNonNull(channel);
    this.sentAt = Objects.requireNonNull(sentAt);
    this.status = Objects.requireNonNull(status);
    this.failureReason = failureReason;
    this.resolvedByReconciliation = resolvedByReconciliation;
    this.resolvedAt = resolvedAt;
  }

  public static PaymentOrder send(
      TransferId transferId, AccountNumber debtorAccount, String beneficiaryName, String destination, Money amount,
      PaymentChannel channel, Instant now) {
    var order = new PaymentOrder(
        UUID.randomUUID(), transferId, debtorAccount, beneficiaryName, destination, amount, channel, now,
        OrderStatus.SENT, null, false, null);
    order.events.add(new PaymentOrderSent(transferId, order.id, now));
    return order;
  }

  public static PaymentOrder reconstitute(
      UUID id, TransferId transferId, AccountNumber debtorAccount, String beneficiaryName, String destination,
      Money amount, PaymentChannel channel, Instant sentAt, OrderStatus status, String failureReason,
      boolean resolvedByReconciliation, Instant resolvedAt) {
    return new PaymentOrder(
        id, transferId, debtorAccount, beneficiaryName, destination, amount, channel, sentAt, status,
        failureReason, resolvedByReconciliation, resolvedAt);
  }

  /** Applique la réponse du rail à l'envoi. */
  public void recordSendOutcome(RailOutcome outcome, Instant now) {
    if (status != OrderStatus.SENT) {
      return;
    }
    switch (outcome) {
      case RailOutcome.Settled settled -> settle(false, now);
      case RailOutcome.Rejected rejected -> fail(rejected.reason(), false, now);
      case RailOutcome.Pending pending -> markUnknown("PENDING_AT_RAIL", now);
      case RailOutcome.NotFound notFound -> markUnknown("NOT_FOUND_AFTER_SEND", now);
      case RailOutcome.NoAnswer noAnswer -> markUnknown(noAnswer.cause(), now);
    }
  }

  /**
   * Applique le statut lu par la réconciliation. Un ordre inconnu du rail n'a jamais été reçu : il échoue
   * et ses fonds sont extournés. Sans réponse ou encore en cours, l'ordre reste en attente.
   */
  public void reconcile(RailOutcome outcome, Instant now) {
    if (status.isFinal()) {
      return;
    }
    switch (outcome) {
      case RailOutcome.Settled settled -> settle(true, now);
      case RailOutcome.Rejected rejected -> fail(rejected.reason(), true, now);
      case RailOutcome.NotFound notFound -> fail(NOT_RECEIVED_BY_RAIL, true, now);
      case RailOutcome.Pending pending -> markUnknown("PENDING_AT_RAIL", now);
      case RailOutcome.NoAnswer noAnswer -> markUnknown(noAnswer.cause(), now);
    }
  }

  private void settle(boolean byReconciliation, Instant now) {
    resolve(OrderStatus.SETTLED, byReconciliation, now);
    events.add(new PaymentSettled(transferId, channel, byReconciliation, now));
  }

  private void fail(String reason, boolean byReconciliation, Instant now) {
    failureReason = reason;
    resolve(OrderStatus.FAILED, byReconciliation, now);
    events.add(new PaymentFailed(transferId, reason, byReconciliation, now));
  }

  private void markUnknown(String cause, Instant now) {
    if (status == OrderStatus.SENT) {
      status = OrderStatus.UNKNOWN;
      events.add(new PaymentUnknown(transferId, cause, now));
    }
  }

  private void resolve(OrderStatus target, boolean byReconciliation, Instant now) {
    status = target;
    resolvedByReconciliation = byReconciliation;
    resolvedAt = now;
  }

  public List<DomainEvent> pullEvents() {
    var pulled = List.copyOf(events);
    events.clear();
    return pulled;
  }

  public UUID id() {
    return id;
  }

  public TransferId transferId() {
    return transferId;
  }

  public AccountNumber debtorAccount() {
    return debtorAccount;
  }

  public String beneficiaryName() {
    return beneficiaryName;
  }

  public String destination() {
    return destination;
  }

  public Money amount() {
    return amount;
  }

  public PaymentChannel channel() {
    return channel;
  }

  public Instant sentAt() {
    return sentAt;
  }

  public OrderStatus status() {
    return status;
  }

  public String failureReason() {
    return failureReason;
  }

  public boolean resolvedByReconciliation() {
    return resolvedByReconciliation;
  }

  public Instant resolvedAt() {
    return resolvedAt;
  }
}
