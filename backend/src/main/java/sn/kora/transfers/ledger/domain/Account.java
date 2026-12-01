package sn.kora.transfers.ledger.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import sn.kora.transfers.events.ReservationRefusal;
import sn.kora.transfers.ledger.AccountStatus;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;

/** Compte du ledger. Ses soldes ne sont pas stockés : ils sont calculés à partir des écritures. */
public final class Account {

  private final UUID id;
  private final AccountNumber number;
  private final AccountType type;
  private AccountStatus status;
  private final Instant createdAt;

  private Account(UUID id, AccountNumber number, AccountType type, AccountStatus status, Instant createdAt) {
    this.id = Objects.requireNonNull(id);
    this.number = Objects.requireNonNull(number);
    this.type = Objects.requireNonNull(type);
    this.status = Objects.requireNonNull(status);
    this.createdAt = Objects.requireNonNull(createdAt);
  }

  public static Account openCustomer(AccountNumber number, Instant now) {
    return new Account(UUID.randomUUID(), number, AccountType.CUSTOMER, AccountStatus.ACTIVE, now);
  }

  public static Account reconstitute(
      UUID id, AccountNumber number, AccountType type, AccountStatus status, Instant createdAt) {
    return new Account(id, number, type, status, createdAt);
  }

  /** Motif de refus d'une réservation, ou vide si elle est possible avec ce solde disponible. */
  public Optional<ReservationRefusal> refusalFor(Money amount, Money available) {
    if (type != AccountType.CUSTOMER) {
      return Optional.of(ReservationRefusal.NOT_A_CUSTOMER_ACCOUNT);
    }
    if (status == AccountStatus.BLOCKED) {
      return Optional.of(ReservationRefusal.ACCOUNT_BLOCKED);
    }
    if (available.lessThan(amount)) {
      return Optional.of(ReservationRefusal.INSUFFICIENT_FUNDS);
    }
    return Optional.empty();
  }

  public void block() {
    status = AccountStatus.BLOCKED;
  }

  public void unblock() {
    status = AccountStatus.ACTIVE;
  }

  public UUID id() {
    return id;
  }

  public AccountNumber number() {
    return number;
  }

  public AccountType type() {
    return type;
  }

  public AccountStatus status() {
    return status;
  }

  public Instant createdAt() {
    return createdAt;
  }
}
