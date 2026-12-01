package sn.kora.transfers.ledger.application;

import java.util.Optional;
import java.util.UUID;

import sn.kora.transfers.ledger.domain.Hold;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

public interface HoldRepository {

  Optional<Hold> findByTransferId(TransferId transferId);

  /** Charge le hold et le verrouille jusqu'à la fin de la transaction. */
  Optional<Hold> lockByTransferId(TransferId transferId);

  Money activeTotal(UUID accountId);

  void insert(Hold hold);

  void update(Hold hold);
}
