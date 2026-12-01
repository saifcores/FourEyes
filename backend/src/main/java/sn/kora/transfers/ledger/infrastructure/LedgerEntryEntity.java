package sn.kora.transfers.ledger.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import sn.kora.transfers.ledger.domain.JournalEntry;
import sn.kora.transfers.ledger.domain.Posting;

@Entity
@Immutable
@Table(schema = "ledger", name = "ledger_entry")
class LedgerEntryEntity {

  @Id
  private UUID id;

  @Column(name = "journal_id", nullable = false)
  private UUID journalId;

  @Column(name = "account_id", nullable = false)
  private UUID accountId;

  @Column(name = "debit_xof", nullable = false)
  private long debitXof;

  @Column(name = "credit_xof", nullable = false)
  private long creditXof;

  @Column(nullable = false)
  private Instant at;

  protected LedgerEntryEntity() {
  }

  static LedgerEntryEntity from(JournalEntry entry, Posting posting) {
    var entity = new LedgerEntryEntity();
    entity.id = UUID.randomUUID();
    entity.journalId = entry.id();
    entity.accountId = posting.accountId();
    entity.debitXof = posting.debit().amountXof();
    entity.creditXof = posting.credit().amountXof();
    entity.at = entry.postedAt();
    return entity;
  }
}
