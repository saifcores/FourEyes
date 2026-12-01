package sn.kora.transfers.ledger.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

/** Réservation de fonds d'un virement. Un hold actif finit soit capturé, soit libéré, une seule fois. */
public final class Hold {

  private final UUID id;
  private final TransferId transferId;
  private final UUID accountId;
  private final Money amount;
  private HoldStatus status;
  private final Instant createdAt;
  private Instant updatedAt;

  private Hold(
      UUID id, TransferId transferId, UUID accountId, Money amount, HoldStatus status,
      Instant createdAt, Instant updatedAt) {
    this.id = Objects.requireNonNull(id);
    this.transferId = Objects.requireNonNull(transferId);
    this.accountId = Objects.requireNonNull(accountId);
    this.amount = Objects.requireNonNull(amount).requirePositive();
    this.status = Objects.requireNonNull(status);
    this.createdAt = Objects.requireNonNull(createdAt);
    this.updatedAt = Objects.requireNonNull(updatedAt);
  }

  public static Hold place(TransferId transferId, UUID accountId, Money amount, Instant now) {
    return new Hold(UUID.randomUUID(), transferId, accountId, amount, HoldStatus.ACTIVE, now, now);
  }

  public static Hold reconstitute(
      UUID id, TransferId transferId, UUID accountId, Money amount, HoldStatus status,
      Instant createdAt, Instant updatedAt) {
    return new Hold(id, transferId, accountId, amount, status, createdAt, updatedAt);
  }

  public void capture(Instant now) {
    moveTo(HoldStatus.CAPTURED, now);
  }

  public void release(Instant now) {
    moveTo(HoldStatus.RELEASED, now);
  }

  private void moveTo(HoldStatus target, Instant now) {
    if (status != HoldStatus.ACTIVE) {
      throw new LedgerRuleViolation("Hold %s du virement %s déjà %s : passage à %s impossible"
          .formatted(id, transferId, status, target));
    }
    status = target;
    updatedAt = now;
  }

  public boolean isActive() {
    return status == HoldStatus.ACTIVE;
  }

  public UUID id() {
    return id;
  }

  public TransferId transferId() {
    return transferId;
  }

  public UUID accountId() {
    return accountId;
  }

  public Money amount() {
    return amount;
  }

  public HoldStatus status() {
    return status;
  }

  public Instant createdAt() {
    return createdAt;
  }

  public Instant updatedAt() {
    return updatedAt;
  }
}
