package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/**
 * Publié par {@code transfer} quand une réservation arrive pour un virement déjà rejeté ou annulé :
 * la libération déclenchée par le rejet a pu passer avant la pose du hold.
 */
public record TransferFundsReleaseRequested(TransferId transferId, Instant occurredAt) implements DomainEvent {
}
