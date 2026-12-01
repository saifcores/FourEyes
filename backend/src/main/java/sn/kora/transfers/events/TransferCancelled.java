package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code transfer} à l'entrée dans l'état final {@code CANCELLED}. */
public record TransferCancelled(TransferId transferId, Instant occurredAt) implements DomainEvent {
}
