package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code ledger} : le hold du virement est posé. */
public record FundsReserved(
    TransferId transferId,
    AccountNumber account,
    Money amount,
    Instant occurredAt) implements DomainEvent {
}
