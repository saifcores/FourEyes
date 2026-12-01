package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/** Publié par {@code approval} quand la décision finale est prise, automatiquement ou par un checker. */
public record ApprovalDecided(
    TransferId transferId,
    ApprovalOutcome outcome,
    boolean automatic,
    UserId decidedBy,
    String comment,
    Instant occurredAt) implements DomainEvent {
}
