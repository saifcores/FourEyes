package sn.kora.transfers.transfer.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import sn.kora.transfers.events.RejectionReason;
import sn.kora.transfers.events.TransferApproved;
import sn.kora.transfers.events.TransferCancelled;
import sn.kora.transfers.events.TransferFundsReleaseRequested;
import sn.kora.transfers.events.TransferRejected;
import sn.kora.transfers.events.TransferSubmitted;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;

/**
 * Agrégat virement. Les commandes des acteurs lèvent une exception si la transition est interdite ;
 * les réactions aux événements des autres modules ignorent les rejeux et les événements tardifs.
 */
public final class Transfer {

  private final TransferId id;
  private final String idempotencyKey;
  private final String requestFingerprint;
  private final UserId makerId;
  private final AccountNumber debtorAccount;
  private final Beneficiary beneficiary;
  private final Money amount;
  private final PaymentChannel channel;
  private final Instant createdAt;
  private TransferStatus status;
  private boolean fundsReserved;
  private boolean approvalGranted;
  private RejectionReason rejectionReason;
  private Instant updatedAt;
  private final long version;

  private final List<TransitionRecord> transitions = new ArrayList<>();
  private final List<DomainEvent> events = new ArrayList<>();

  private Transfer(
      TransferId id, String idempotencyKey, String requestFingerprint, UserId makerId,
      AccountNumber debtorAccount, Beneficiary beneficiary, Money amount, PaymentChannel channel,
      Instant createdAt, TransferStatus status, boolean fundsReserved, boolean approvalGranted,
      RejectionReason rejectionReason, Instant updatedAt, long version) {
    this.id = Objects.requireNonNull(id);
    this.idempotencyKey = Objects.requireNonNull(idempotencyKey);
    this.requestFingerprint = Objects.requireNonNull(requestFingerprint);
    this.makerId = Objects.requireNonNull(makerId);
    this.debtorAccount = Objects.requireNonNull(debtorAccount);
    this.beneficiary = Objects.requireNonNull(beneficiary);
    this.amount = Objects.requireNonNull(amount).requirePositive();
    this.channel = Objects.requireNonNull(channel);
    this.createdAt = Objects.requireNonNull(createdAt);
    this.status = Objects.requireNonNull(status);
    this.fundsReserved = fundsReserved;
    this.approvalGranted = approvalGranted;
    this.rejectionReason = rejectionReason;
    this.updatedAt = Objects.requireNonNull(updatedAt);
    this.version = version;
  }

  public static Transfer draft(
      String idempotencyKey, String requestFingerprint, UserId makerId, AccountNumber debtorAccount,
      Beneficiary beneficiary, Money amount, PaymentChannel channel, Instant now) {
    var transfer = new Transfer(
        TransferId.newId(), idempotencyKey, requestFingerprint, makerId, debtorAccount, beneficiary, amount,
        channel, now, TransferStatus.DRAFT, false, false, null, now, 0);
    transfer.transitions.add(new TransitionRecord(transfer.id, null, TransferStatus.DRAFT, makerId, null, true, now));
    return transfer;
  }

  public static Transfer reconstitute(
      TransferId id, String idempotencyKey, String requestFingerprint, UserId makerId,
      AccountNumber debtorAccount, Beneficiary beneficiary, Money amount, PaymentChannel channel,
      Instant createdAt, TransferStatus status, boolean fundsReserved, boolean approvalGranted,
      RejectionReason rejectionReason, Instant updatedAt, long version) {
    return new Transfer(
        id, idempotencyKey, requestFingerprint, makerId, debtorAccount, beneficiary, amount, channel,
        createdAt, status, fundsReserved, approvalGranted, rejectionReason, updatedAt, version);
  }

  // Commandes des acteurs

  public void submit(UserId actor, Instant now) {
    requireMaker(actor);
    moveTo(TransferStatus.SUBMITTED, actor, null, now);
    events.add(new TransferSubmitted(
        id, makerId, debtorAccount, beneficiary.id(), beneficiary.name(), beneficiary.destination(),
        beneficiary.registeredAt(), amount, channel, now));
  }

  public void cancel(UserId actor, Instant now) {
    requireMaker(actor);
    moveTo(TransferStatus.CANCELLED, actor, "CANCELLED_BY_MAKER", now);
    events.add(new TransferCancelled(id, now));
  }

  // Réactions aux autres modules

  public void screeningBlocked(RejectionReason reason, Instant now) {
    reject(reason, now);
  }

  public void complianceReviewRequired(Instant now) {
    if (status == TransferStatus.SUBMITTED) {
      moveTo(TransferStatus.PENDING_APPROVAL, UserId.SYSTEM, "COMPLIANCE_REVIEW", now);
    }
  }

  public void approvalRequired(String level, Instant now) {
    if (status == TransferStatus.SUBMITTED) {
      moveTo(TransferStatus.PENDING_APPROVAL, UserId.SYSTEM, "APPROVAL_" + level, now);
    }
  }

  public void fundsReserved(Instant now) {
    if (status == TransferStatus.REJECTED || status == TransferStatus.CANCELLED) {
      events.add(new TransferFundsReleaseRequested(id, now));
      return;
    }
    if (fundsReserved || !awaitsDecision()) {
      return;
    }
    fundsReserved = true;
    updatedAt = now;
    approveIfComplete(now);
  }

  public void fundsReservationFailed(RejectionReason reason, Instant now) {
    reject(reason, now);
  }

  public void approvalGranted(UserId decidedBy, Instant now) {
    if (approvalGranted || !awaitsDecision()) {
      return;
    }
    approvalGranted = true;
    updatedAt = now;
    approveIfComplete(now, decidedBy);
  }

  public void approvalRefused(RejectionReason reason, Instant now) {
    reject(reason, now);
  }

  public void paymentSent(Instant now) {
    if (status == TransferStatus.APPROVED) {
      moveTo(TransferStatus.PROCESSING, UserId.SYSTEM, null, now);
    }
  }

  public void paymentSettled(boolean byReconciliation, Instant now) {
    paymentSent(now);
    if (awaitsRail()) {
      moveTo(TransferStatus.SETTLED, UserId.SYSTEM, byReconciliation ? "RECONCILIATION" : null, now);
    }
  }

  public void paymentFailed(String railReason, boolean byReconciliation, Instant now) {
    paymentSent(now);
    if (awaitsRail()) {
      var reason = byReconciliation ? "RECONCILIATION: " + railReason : railReason;
      moveTo(TransferStatus.FAILED, UserId.SYSTEM, reason, now);
    }
  }

  public void paymentUnknown(String cause, Instant now) {
    paymentSent(now);
    if (status == TransferStatus.PROCESSING) {
      moveTo(TransferStatus.UNKNOWN, UserId.SYSTEM, cause, now);
    }
  }

  private boolean awaitsRail() {
    return status == TransferStatus.PROCESSING || status == TransferStatus.UNKNOWN;
  }

  private void approveIfComplete(Instant now) {
    approveIfComplete(now, UserId.SYSTEM);
  }

  private void approveIfComplete(Instant now, UserId actor) {
    if (fundsReserved && approvalGranted) {
      moveTo(TransferStatus.APPROVED, actor, null, now);
      events.add(new TransferApproved(
          id, debtorAccount, beneficiary.name(), beneficiary.destination(), amount, channel, now));
    }
  }

  private void reject(RejectionReason reason, Instant now) {
    if (!awaitsDecision()) {
      return;
    }
    rejectionReason = reason;
    moveTo(TransferStatus.REJECTED, UserId.SYSTEM, reason.name(), now);
    events.add(new TransferRejected(id, reason, now));
  }

  private boolean awaitsDecision() {
    return status == TransferStatus.SUBMITTED || status == TransferStatus.PENDING_APPROVAL;
  }

  private void requireMaker(UserId actor) {
    if (!makerId.equals(actor)) {
      throw new NotTheMakerException(id, actor);
    }
  }

  private void moveTo(TransferStatus target, UserId actor, String reason, Instant now) {
    if (!TransitionPolicy.allows(status, target)) {
      throw new IllegalTransitionException(id, status, target);
    }
    transitions.add(new TransitionRecord(id, status, target, actor, reason, true, now));
    status = target;
    updatedAt = now;
  }

  /** Transitions appliquées depuis le chargement, à journaliser. */
  public List<TransitionRecord> pullTransitions() {
    var pulled = List.copyOf(transitions);
    transitions.clear();
    return pulled;
  }

  /** Événements produits depuis le chargement, à publier dans la transaction. */
  public List<DomainEvent> pullEvents() {
    var pulled = List.copyOf(events);
    events.clear();
    return pulled;
  }

  public TransferId id() {
    return id;
  }

  public String idempotencyKey() {
    return idempotencyKey;
  }

  public String requestFingerprint() {
    return requestFingerprint;
  }

  public UserId makerId() {
    return makerId;
  }

  public AccountNumber debtorAccount() {
    return debtorAccount;
  }

  public Beneficiary beneficiary() {
    return beneficiary;
  }

  public Money amount() {
    return amount;
  }

  public PaymentChannel channel() {
    return channel;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public TransferStatus status() {
    return status;
  }

  public boolean isFundsReserved() {
    return fundsReserved;
  }

  public boolean isApprovalGranted() {
    return approvalGranted;
  }

  public RejectionReason rejectionReason() {
    return rejectionReason;
  }

  public Instant updatedAt() {
    return updatedAt;
  }

  public long version() {
    return version;
  }
}
