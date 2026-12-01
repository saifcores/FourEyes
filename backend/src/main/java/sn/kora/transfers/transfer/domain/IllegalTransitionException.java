package sn.kora.transfers.transfer.domain;

import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.transfer.TransferStatus;

public class IllegalTransitionException extends BusinessRuleException {

  private final TransferId transferId;
  private final TransferStatus from;
  private final TransferStatus to;

  public IllegalTransitionException(TransferId transferId, TransferStatus from, TransferStatus to) {
    super(Kind.CONFLICT, "ILLEGAL_TRANSITION",
        "Transition interdite pour le virement %s : %s → %s".formatted(transferId, from, to));
    this.transferId = transferId;
    this.from = from;
    this.to = to;
  }

  public TransferId transferId() {
    return transferId;
  }

  public TransferStatus from() {
    return from;
  }

  public TransferStatus to() {
    return to;
  }
}
