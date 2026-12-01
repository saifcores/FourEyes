package sn.kora.transfers.ledger.domain;

import java.util.Objects;
import java.util.UUID;

import sn.kora.transfers.shared.Money;

/** Ligne d'écriture : soit au débit, soit au crédit, d'un montant strictement positif. */
public record Posting(UUID accountId, Money debit, Money credit) {

  public Posting {
    Objects.requireNonNull(accountId);
    Objects.requireNonNull(debit);
    Objects.requireNonNull(credit);
    if (debit.signum() < 0 || credit.signum() < 0 || (debit.signum() > 0) == (credit.signum() > 0)) {
      throw new LedgerRuleViolation(
          "Une ligne est soit au débit, soit au crédit, d'un montant positif : débit %s, crédit %s"
              .formatted(debit, credit));
    }
  }

  public static Posting debit(UUID accountId, Money amount) {
    return new Posting(accountId, amount, Money.ZERO);
  }

  public static Posting credit(UUID accountId, Money amount) {
    return new Posting(accountId, Money.ZERO, amount);
  }
}
