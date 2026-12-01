package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/** Publié par {@code screening} : déclaration de soupçon simulée (aucun envoi réel à la CENTIF). */
public record SuspiciousActivityReported(
    TransferId transferId,
    UserId analystId,
    String alertDetails,
    String comment,
    Instant occurredAt) implements DomainEvent {
}
