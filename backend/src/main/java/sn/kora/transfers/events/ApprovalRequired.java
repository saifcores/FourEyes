package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/** Publié par {@code approval} : le virement attend une validation humaine jusqu'au niveau indiqué. */
public record ApprovalRequired(
    TransferId transferId,
    ApprovalLevel requiredLevel,
    Instant expiresAt,
    Instant occurredAt) implements DomainEvent {
}
