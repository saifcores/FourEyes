package sn.kora.transfers.ledger;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;

/** Vue d'un compte : solde disponible = solde comptable − holds actifs. */
public record AccountSnapshot(
    AccountNumber number,
    AccountStatus status,
    Money bookBalance,
    Money heldAmount,
    Money availableBalance) {
}
