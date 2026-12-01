package sn.kora.transfers.ledger.infrastructure;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

import sn.kora.transfers.ledger.domain.JournalEntry;
import sn.kora.transfers.ledger.domain.JournalType;
import sn.kora.transfers.shared.TransferId;

@Entity
@Immutable
@Table(schema = "ledger", name = "journal")
class JournalEntity {

  @Id
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false)
  private JournalType type;

  @Column(name = "transfer_id")
  private UUID transferId;

  @Column(name = "posted_at", nullable = false)
  private Instant postedAt;

  protected JournalEntity() {
  }

  static JournalEntity from(JournalEntry entry) {
    var entity = new JournalEntity();
    entity.id = entry.id();
    entity.type = entry.type();
    entity.transferId = entry.transferId().map(TransferId::value).orElse(null);
    entity.postedAt = entry.postedAt();
    return entity;
  }
}
