package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code transfer} à l'entrée dans l'état final {@code REJECTED}. */
public record TransferRejected(TransferId transferId, RejectionReason reason, Instant occurredAt)
    implements DomainEvent {
}
