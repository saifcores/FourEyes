package sn.kora.transfers.events;

import java.time.Instant;
import java.util.UUID;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code settlement} quand l'ordre est enregistré {@code SENT}, avant l'appel au rail. */
public record PaymentOrderSent(TransferId transferId, UUID orderId, Instant occurredAt) implements DomainEvent {
}
