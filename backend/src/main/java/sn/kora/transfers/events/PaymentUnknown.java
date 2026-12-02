package sn.kora.transfers.events;

import java.time.Instant;

import sn.kora.transfers.shared.DomainEvent;
import sn.kora.transfers.shared.TransferId;

/** Résultat du rail inconnu (timeout, erreur réseau) : l'ordre n'est jamais renvoyé (ADR-0006). */
public record PaymentUnknown(TransferId transferId, String cause, Instant occurredAt) implements DomainEvent {
}
