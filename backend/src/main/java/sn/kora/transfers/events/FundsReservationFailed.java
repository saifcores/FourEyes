package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code ledger} : le hold n'a pas pu être posé, aucun fonds n'est immobilisé. */
public record FundsReservationFailed(
    TransferId transferId,
    AccountNumber account,
    Money amount,
    ReservationRefusal reason,
    Instant occurredAt) implements DomainEvent {
}
