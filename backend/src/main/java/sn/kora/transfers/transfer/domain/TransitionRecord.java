package sn.kora.transfers.transfer.domain;

import java.time.Instant;

import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;

/** Entrée de la piste d'audit : une transition appliquée ou une tentative refusée. */
public record TransitionRecord(
    TransferId transferId,
    TransferStatus from,
    TransferStatus to,
    UserId actor,
    String reason,
    boolean accepted,
    Instant at) {
}
