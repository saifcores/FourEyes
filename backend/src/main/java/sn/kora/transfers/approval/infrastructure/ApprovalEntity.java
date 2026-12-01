package sn.kora.transfers.approval.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import sn.kora.transfers.approval.domain.Decision;
import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.shared.UserId;

/** Une décision par validateur et par niveau ; {@code maker_id} est recopié pour la contrainte des quatre yeux. */
@Entity
@Immutable
@Table(schema = "approval", name = "approval")
class ApprovalEntity {

  @Id
  private UUID id;

  @Column(name = "maker_id", nullable = false)
  private String makerId;

  @Column(name = "approver_id", nullable = false)
  private String approverId;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private ApprovalLevel level;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private Decision.Verdict decision;

  private String comment;

  @Column(name = "decided_at", nullable = false)
  private Instant decidedAt;

  protected ApprovalEntity() {
  }

  ApprovalEntity(UserId makerId, Decision decision) {
    this.id = UUID.randomUUID();
    this.makerId = makerId.value();
    this.approverId = decision.approverId().value();
    this.level = decision.level();
    this.decision = decision.verdict();
    this.comment = decision.comment();
    this.decidedAt = decision.decidedAt();
  }

  Decision toDomain() {
    return new Decision(UserId.of(approverId), level, decision, comment, decidedAt);
  }
}
