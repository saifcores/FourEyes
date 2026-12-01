package sn.kora.transfers.approval.infrastructure;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import sn.kora.transfers.approval.domain.ApprovalRequest;
import sn.kora.transfers.approval.domain.RequestStatus;
import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

@Entity
@Table(schema = "approval", name = "approval_request")
class ApprovalRequestEntity {

  @Id
  private UUID id;

  @Column(name = "transfer_id", nullable = false, unique = true, updatable = false)
  private UUID transferId;

  @Column(name = "maker_id", nullable = false, updatable = false)
  private String makerId;

  @Column(name = "amount_xof", nullable = false, updatable = false)
  private long amountXof;

  @Enumerated(EnumType.STRING)
  @Column(name = "required_level", nullable = false, updatable = false)
  private ApprovalLevel requiredLevel;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "expires_at", nullable = false, updatable = false)
  private Instant expiresAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private RequestStatus status;

  @Column(name = "decided_at")
  private Instant decidedAt;

  @OneToMany(cascade = CascadeType.PERSIST, fetch = FetchType.EAGER)
  @JoinColumn(name = "approval_request_id", nullable = false, updatable = false)
  @OrderBy("decidedAt")
  private List<ApprovalEntity> decisions = new ArrayList<>();

  @Version
  private long version;

  protected ApprovalRequestEntity() {
  }

  ApprovalRequestEntity(ApprovalRequest request) {
    id = request.id();
    transferId = request.transferId().value();
    makerId = request.makerId().value();
    amountXof = request.amount().amountXof();
    requiredLevel = request.requiredLevel();
    createdAt = request.createdAt();
    expiresAt = request.expiresAt();
    copyStateFrom(request);
  }

  void copyStateFrom(ApprovalRequest request) {
    status = request.status();
    decidedAt = request.decidedAt();
    var known = decisions.size();
    request.decisions().stream().skip(known)
        .forEach(decision -> decisions.add(new ApprovalEntity(request.makerId(), decision)));
  }

  ApprovalRequest toDomain() {
    return ApprovalRequest.reconstitute(
        id, new TransferId(transferId), UserId.of(makerId), Money.xof(amountXof), requiredLevel, createdAt,
        expiresAt, decisions.stream().map(ApprovalEntity::toDomain).toList(), status, decidedAt);
  }
}
