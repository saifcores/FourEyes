package sn.kora.transfers.ledger.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import sn.kora.transfers.ledger.AccountStatus;
import sn.kora.transfers.ledger.domain.Account;
import sn.kora.transfers.ledger.domain.AccountType;
import sn.kora.transfers.shared.AccountNumber;

@Entity
@Table(schema = "ledger", name = "account")
class AccountEntity {

  @Id
  private UUID id;

  @Column(nullable = false, unique = true)
  private String number;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private AccountType type;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private AccountStatus status;

  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  protected AccountEntity() {
  }

  static AccountEntity from(Account account) {
    var entity = new AccountEntity();
    entity.id = account.id();
    entity.number = account.number().value();
    entity.type = account.type();
    entity.status = account.status();
    entity.createdAt = account.createdAt();
    return entity;
  }

  void copyStateFrom(Account account) {
    status = account.status();
  }

  Account toDomain() {
    return Account.reconstitute(id, AccountNumber.of(number), type, status, createdAt);
  }
}
