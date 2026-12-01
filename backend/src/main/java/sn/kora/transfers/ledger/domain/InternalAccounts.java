package sn.kora.transfers.ledger.domain;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.PaymentChannel;

/** Comptes internes de la banque, créés par la migration {@code V101}. */
public final class InternalAccounts {

  public static final AccountNumber EQUITY = AccountNumber.of("SN-KORA-900000");
  public static final AccountNumber TRANSIT = AccountNumber.of("SN-KORA-900001");

  private InternalAccounts() {
  }

  public static AccountNumber clearingFor(PaymentChannel channel) {
    return switch (channel) {
      case INTERNAL -> AccountNumber.of("SN-KORA-900010");
      case INTERBANK -> AccountNumber.of("SN-KORA-900011");
      case MOBILE_MONEY -> AccountNumber.of("SN-KORA-900012");
    };
  }
}
