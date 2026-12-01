package sn.kora.transfers.ledger.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import sn.kora.transfers.ledger.domain.Hold;
import sn.kora.transfers.ledger.domain.HoldStatus;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

@Entity
@Table(schema = "ledger", name = "hold")
class HoldEntity {

  @Id
  private UUID id;

  @Column(name = "transfer_id", nullable = false, unique = true)
  private UUID transferId;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "amount_xof", nullable = false)
  private long amountXof;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private HoldStatus status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected HoldEntity() {
  }

  static HoldEntity from(Hold hold) {
    var entity = new HoldEntity();
    entity.id = hold.id();
    entity.transferId = hold.transferId().value();
    entity.accountId = hold.accountId();
    entity.amountXof = hold.amount().amountXof();
    entity.createdAt = hold.createdAt();
    entity.copyStateFrom(hold);
    return entity;
  }

  void copyStateFrom(Hold hold) {
    status = hold.status();
    updatedAt = hold.updatedAt();
  }

  Hold toDomain() {
    return Hold.reconstitute(
        id, new TransferId(transferId), accountId, Money.xof(amountXof), status, createdAt, updatedAt);
  }
}
