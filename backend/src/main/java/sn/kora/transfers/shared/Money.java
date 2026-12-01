package sn.kora.transfers.shared;

/**
 * Montant en francs CFA (XOF). Le XOF n'a pas de subdivision : le montant est un entier.
 * Un montant peut être négatif (solde d'un compte interne) ; les montants d'opération
 * se valident avec {@link #requirePositive()}.
 */
public record Money(long amountXof) implements Comparable<Money> {

  public static final Money ZERO = new Money(0);

  public static Money xof(long amountXof) {
    return new Money(amountXof);
  }

  public Money plus(Money other) {
    return new Money(Math.addExact(amountXof, other.amountXof));
  }

  public Money minus(Money other) {
    return new Money(Math.subtractExact(amountXof, other.amountXof));
  }

  public boolean lessThan(Money other) {
    return compareTo(other) < 0;
  }

  public boolean greaterThan(Money other) {
    return compareTo(other) > 0;
  }

  public int signum() {
    return Long.signum(amountXof);
  }

  public Money requirePositive() {
    if (amountXof <= 0) {
      throw new IllegalArgumentException("Le montant doit être strictement positif : %d XOF".formatted(amountXof));
    }
    return this;
  }

  @Override
  public int compareTo(Money other) {
    return Long.compare(amountXof, other.amountXof);
  }

  @Override
  public String toString() {
    return "%d XOF".formatted(amountXof);
  }
}
