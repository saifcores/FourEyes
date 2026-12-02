package sn.kora.transfers.transfer.application;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.domain.Transfer;

public interface TransferRepository {

  Optional<Transfer> findById(TransferId id);

  /** Charge le virement et le verrouille jusqu'à la fin de la transaction. */
  Optional<Transfer> lockById(TransferId id);

  Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

  List<Transfer> search(UserId makerId, TransferStatus status, int limit);

  Map<TransferStatus, Long> countByStatus();

  long countAll();

  void insert(Transfer transfer);

  void update(Transfer transfer);
}
