package sn.kora.transfers.transfer.domain;

import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

public class NotTheMakerException extends BusinessRuleException {

  public NotTheMakerException(TransferId transferId, UserId actor) {
    super(Kind.FORBIDDEN, "NOT_THE_MAKER",
        "%s n'est pas l'initiateur du virement %s".formatted(actor, transferId));
  }
}
