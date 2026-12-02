package sn.kora.transfers.transfer.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.domain.TransitionRecord;

@Entity
@Immutable
@Table(schema = "transfer", name = "transition_log")
class TransitionLogEntity {

  @Id
  private UUID id;

  @Column(name = "transfer_id", nullable = false)
  private UUID transferId;

  @Enumerated(EnumType.STRING)
  @Column(name = "from_status")
  private TransferStatus fromStatus;

  @Enumerated(EnumType.STRING)
  @Column(name = "to_status", nullable = false)
  private TransferStatus toStatus;

  @Column(nullable = false)
  private String actor;

  private String reason;

  @Column(nullable = false)
  private boolean accepted;

  @Column(nullable = false)
  private Instant at;

  @Column(insertable = false, updatable = false)
  private Long seq;

  protected TransitionLogEntity() {
  }

  static TransitionLogEntity from(TransitionRecord record) {
    var entity = new TransitionLogEntity();
    entity.id = UUID.randomUUID();
    entity.transferId = record.transferId().value();
    entity.fromStatus = record.from();
    entity.toStatus = record.to();
    entity.actor = record.actor().value();
    entity.reason = record.reason();
    entity.accepted = record.accepted();
    entity.at = record.at();
    return entity;
  }

  TransitionRecord toDomain() {
    return new TransitionRecord(
        new TransferId(transferId), fromStatus, toStatus, UserId.of(actor), reason, accepted, at);
  }
}
