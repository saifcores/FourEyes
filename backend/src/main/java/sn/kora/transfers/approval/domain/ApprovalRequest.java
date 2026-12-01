package sn.kora.transfers.approval.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import sn.kora.transfers.events.ApprovalDecided;
import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.events.ApprovalOutcome;
import sn.kora.transfers.events.ApprovalRequired;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/** Demande d'approbation d'un virement : une seule par virement, jamais rouverte (ADR-0004, ADR-0005). */
public final class ApprovalRequest {

  private final UUID id;
  private final TransferId transferId;
  private final UserId makerId;
  private final Money amount;
  private final ApprovalLevel requiredLevel;
  private final Instant createdAt;
  private final Instant expiresAt;
  private final List<Decision> decisions;
  private RequestStatus status;
  private Instant decidedAt;

  private final List<DomainEvent> events = new ArrayList<>();

  private ApprovalRequest(
      UUID id, TransferId transferId, UserId makerId, Money amount, ApprovalLevel requiredLevel,
      Instant createdAt, Instant expiresAt, List<Decision> decisions, RequestStatus status, Instant decidedAt) {
    this.id = Objects.requireNonNull(id);
    this.transferId = Objects.requireNonNull(transferId);
    this.makerId = Objects.requireNonNull(makerId);
    this.amount = Objects.requireNonNull(amount);
    this.requiredLevel = Objects.requireNonNull(requiredLevel);
    this.createdAt = Objects.requireNonNull(createdAt);
    this.expiresAt = Objects.requireNonNull(expiresAt);
    this.decisions = new ArrayList<>(decisions);
    this.status = Objects.requireNonNull(status);
    this.decidedAt = decidedAt;
  }

  public static ApprovalRequest open(
      TransferId transferId, UserId makerId, Money amount, ApprovalLevel requiredLevel, Instant now,
      Instant expiresAt) {
    var automatic = requiredLevel == ApprovalLevel.AUTO;
    var request = new ApprovalRequest(
        UUID.randomUUID(), transferId, makerId, amount, requiredLevel, now, expiresAt, List.of(),
        automatic ? RequestStatus.APPROVED : RequestStatus.PENDING, automatic ? now : null);
    request.events.add(automatic
        ? new ApprovalDecided(transferId, ApprovalOutcome.APPROVED, true, UserId.SYSTEM, null, now)
        : new ApprovalRequired(transferId, requiredLevel, expiresAt, now));
    return request;
  }

  public static ApprovalRequest reconstitute(
      UUID id, TransferId transferId, UserId makerId, Money amount, ApprovalLevel requiredLevel,
      Instant createdAt, Instant expiresAt, List<Decision> decisions, RequestStatus status, Instant decidedAt) {
    return new ApprovalRequest(
        id, transferId, makerId, amount, requiredLevel, createdAt, expiresAt, decisions, status, decidedAt);
  }

  public void approve(UserId approver, Set<CheckerRole> roles, String comment, Instant now) {
    var level = checkCanDecide(approver, roles);
    decisions.add(new Decision(approver, level, Decision.Verdict.APPROVED, comment, now));
    if (level == requiredLevel) {
      finish(RequestStatus.APPROVED, now);
      events.add(new ApprovalDecided(transferId, ApprovalOutcome.APPROVED, false, approver, comment, now));
    }
  }

  public void reject(UserId approver, Set<CheckerRole> roles, String comment, Instant now) {
    var level = checkCanDecide(approver, roles);
    decisions.add(new Decision(approver, level, Decision.Verdict.REJECTED, comment, now));
    finish(RequestStatus.REJECTED, now);
    events.add(new ApprovalDecided(transferId, ApprovalOutcome.REJECTED, false, approver, comment, now));
  }

  public boolean expireIfOverdue(Instant now) {
    if (status != RequestStatus.PENDING || now.isBefore(expiresAt)) {
      return false;
    }
    finish(RequestStatus.EXPIRED, now);
    events.add(new ApprovalDecided(transferId, ApprovalOutcome.EXPIRED, true, UserId.SYSTEM, null, now));
    return true;
  }

  public void close(Instant now) {
    if (status == RequestStatus.PENDING) {
      finish(RequestStatus.CLOSED, now);
    }
  }

  /** Niveau de la prochaine décision attendue. */
  public ApprovalLevel nextLevel() {
    return decisions.isEmpty() ? ApprovalLevel.N1 : ApprovalLevel.N2;
  }

  private ApprovalLevel checkCanDecide(UserId approver, Set<CheckerRole> roles) {
    if (status != RequestStatus.PENDING) {
      throw ApprovalRefusedException.notPending(transferId, status);
    }
    if (approver.equals(makerId)) {
      throw ApprovalRefusedException.selfApproval(transferId, approver);
    }
    if (decisions.stream().anyMatch(decision -> decision.approverId().equals(approver))) {
      throw ApprovalRefusedException.alreadyDecided(approver);
    }
    var level = nextLevel();
    var role = CheckerRole.requiredFor(level);
    if (!roles.contains(role)) {
      throw ApprovalRefusedException.missingRole(approver, role);
    }
    return level;
  }

  private void finish(RequestStatus target, Instant now) {
    status = target;
    decidedAt = now;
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

  public UserId makerId() {
    return makerId;
  }

  public Money amount() {
    return amount;
  }

  public ApprovalLevel requiredLevel() {
    return requiredLevel;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant expiresAt() {
    return expiresAt;
  }

  public List<Decision> decisions() {
    return List.copyOf(decisions);
  }

  public RequestStatus status() {
    return status;
  }

  public Instant decidedAt() {
    return decidedAt;
  }
}
