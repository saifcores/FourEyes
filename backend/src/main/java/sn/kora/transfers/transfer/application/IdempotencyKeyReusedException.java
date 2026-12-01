package sn.kora.transfers.transfer.application;

import sn.kora.transfers.shared.BusinessRuleException;

public class IdempotencyKeyReusedException extends BusinessRuleException {

  public IdempotencyKeyReusedException(String key) {
    super(Kind.UNPROCESSABLE, "IDEMPOTENCY_KEY_REUSED",
        "La clé d'idempotence %s a déjà servi pour une requête différente".formatted(key));
  }
}
