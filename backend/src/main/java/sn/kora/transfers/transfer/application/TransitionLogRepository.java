package sn.kora.transfers.transfer.application;

import java.util.List;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.transfer.domain.TransitionRecord;

public interface TransitionLogRepository {

  void append(List<TransitionRecord> records);

  List<TransitionRecord> findByTransfer(TransferId transferId);
}
