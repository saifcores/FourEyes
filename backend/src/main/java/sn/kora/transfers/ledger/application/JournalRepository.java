package sn.kora.transfers.ledger.application;

import sn.kora.transfers.ledger.domain.JournalEntry;
import sn.kora.transfers.ledger.domain.JournalType;
import sn.kora.transfers.shared.TransferId;

public interface JournalRepository {

  boolean exists(TransferId transferId, JournalType type);

  void append(JournalEntry entry);
}
