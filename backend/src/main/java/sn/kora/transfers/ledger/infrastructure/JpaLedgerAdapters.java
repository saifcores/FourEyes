package sn.kora.transfers.ledger.infrastructure;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.stereotype.Repository;

import sn.kora.transfers.ledger.application.AccountRepository;
import sn.kora.transfers.ledger.application.HoldRepository;
import sn.kora.transfers.ledger.application.JournalRepository;
import sn.kora.transfers.ledger.domain.Account;
import sn.kora.transfers.ledger.domain.Hold;
import sn.kora.transfers.ledger.domain.JournalEntry;
import sn.kora.transfers.ledger.domain.JournalType;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

@Repository
class JpaAccountRepository implements AccountRepository {

  private final AccountJpaRepository accounts;
  private final LedgerEntryJpaRepository entries;
  private final EntityManager entityManager;

  JpaAccountRepository(AccountJpaRepository accounts, LedgerEntryJpaRepository entries, EntityManager entityManager) {
    this.accounts = accounts;
    this.entries = entries;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<Account> findByNumber(AccountNumber number) {
    return accounts.findByNumber(number.value()).map(AccountEntity::toDomain);
  }

  @Override
  public Optional<Account> lockByNumber(AccountNumber number) {
    return accounts.lockByNumber(number.value()).map(AccountEntity::toDomain);
  }

  @Override
  public void insert(Account account) {
    entityManager.persist(AccountEntity.from(account));
  }

  @Override
  public void update(Account account) {
    accounts.findById(account.id()).orElseThrow().copyStateFrom(account);
  }

  @Override
  public Money bookBalance(UUID accountId) {
    return Money.xof(entries.bookBalance(accountId));
  }
}

@Repository
class JpaHoldRepository implements HoldRepository {

  private final HoldJpaRepository holds;
  private final EntityManager entityManager;

  JpaHoldRepository(HoldJpaRepository holds, EntityManager entityManager) {
    this.holds = holds;
    this.entityManager = entityManager;
  }

  @Override
  public Optional<Hold> findByTransferId(TransferId transferId) {
    return holds.findByTransferId(transferId.value()).map(HoldEntity::toDomain);
  }

  @Override
  public Optional<Hold> lockByTransferId(TransferId transferId) {
    return holds.lockByTransferId(transferId.value()).map(HoldEntity::toDomain);
  }

  @Override
  public Money activeTotal(UUID accountId) {
    return Money.xof(holds.activeTotal(accountId));
  }

  @Override
  public void insert(Hold hold) {
    entityManager.persist(HoldEntity.from(hold));
  }

  @Override
  public void update(Hold hold) {
    holds.findById(hold.id()).orElseThrow().copyStateFrom(hold);
  }
}

@Repository
class JpaJournalRepository implements JournalRepository {

  private final JournalJpaRepository journals;
  private final EntityManager entityManager;

  JpaJournalRepository(JournalJpaRepository journals, EntityManager entityManager) {
    this.journals = journals;
    this.entityManager = entityManager;
  }

  @Override
  public boolean exists(TransferId transferId, JournalType type) {
    return journals.existsByTransferIdAndType(transferId.value(), type);
  }

  @Override
  public void append(JournalEntry entry) {
    entityManager.persist(JournalEntity.from(entry));
    entry.postings().forEach(posting -> entityManager.persist(LedgerEntryEntity.from(entry, posting)));
    entityManager.flush();
  }
}
