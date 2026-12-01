package sn.kora.transfers.ledger;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

public record FundsReservationFailed(
    TransferId transferId,
    AccountNumber account,
    Money amount,
    ReservationRefusal reason,
    Instant occurredAt) implements DomainEvent {
}
