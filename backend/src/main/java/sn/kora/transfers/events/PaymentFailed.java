package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/**
 * Rejet définitif du rail : les fonds capturés sont extournés.
 *
 * @param reason motif du rail, ou {@code NOT_RECEIVED_BY_RAIL} si la réconciliation ne trouve pas l'ordre
 */
public record PaymentFailed(
    TransferId transferId,
    String reason,
    boolean byReconciliation,
    Instant occurredAt) implements DomainEvent {
}
