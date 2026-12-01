package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

/**
 * Publié par {@code screening} à la fin des contrôles automatiques, puis de nouveau à la fin d'une
 * revue conformité ({@code clearedByCompliance} ou rejet).
 *
 * @param rejectionReason renseigné uniquement si {@code outcome} vaut {@code BLOCKED}
 */
public record ScreeningCompleted(
    TransferId transferId,
    ScreeningOutcome outcome,
    RejectionReason rejectionReason,
    UserId makerId,
    AccountNumber debtorAccount,
    Money amount,
    boolean newBeneficiary,
    boolean clearedByCompliance,
    Instant occurredAt) implements DomainEvent {
}
