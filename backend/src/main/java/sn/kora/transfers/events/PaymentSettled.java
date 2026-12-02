package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

/** @param byReconciliation {@code true} si le résultat a été obtenu par la réconciliation */
public record PaymentSettled(
    TransferId transferId,
    PaymentChannel channel,
    boolean byReconciliation,
    Instant occurredAt) implements DomainEvent {
}
