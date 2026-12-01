package sn.kora.transfers.shared;

import java.util.Objects;
import java.util.regex.Pattern;

/** Numéro de compte au format {@code SN-KORA-000123}. */
public record AccountNumber(String value) {

  private static final Pattern FORMAT = Pattern.compile("[A-Z]{2}-[A-Z0-9]{2,10}-\\d{6}");

  public AccountNumber {
    Objects.requireNonNull(value, "AccountNumber");
    if (!FORMAT.matcher(value).matches()) {
      throw new IllegalArgumentException("Numéro de compte invalide : " + value);
    }
  }

  public static AccountNumber of(String value) {
    return new AccountNumber(value);
  }

  @Override
  public String toString() {
    return value;
  }
}
