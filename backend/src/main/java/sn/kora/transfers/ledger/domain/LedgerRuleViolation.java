package sn.kora.transfers.ledger.domain;

/** Opération contraire aux règles du ledger (journal déséquilibré, hold déjà soldé…). */
public class LedgerRuleViolation extends RuntimeException {

  public LedgerRuleViolation(String message) {
    super(message);
  }
}
