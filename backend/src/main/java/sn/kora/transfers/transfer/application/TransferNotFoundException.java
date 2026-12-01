package sn.kora.transfers.transfer.application;

import sn.kora.transfers.shared.BusinessRuleException;

public class TransferNotFoundException extends BusinessRuleException {

  public TransferNotFoundException(String what) {
    super(Kind.NOT_FOUND, "NOT_FOUND", what + " introuvable");
  }
}
