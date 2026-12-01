package sn.kora.transfers.ledger.domain;

import sn.kora.transfers.shared.BusinessRuleException;

/** Opération contraire aux règles du ledger (journal déséquilibré, hold déjà soldé…). */
public class LedgerRuleViolation extends BusinessRuleException {

  public LedgerRuleViolation(String message) {
    super(Kind.CONFLICT, "LEDGER_RULE_VIOLATION", message);
  }
}
