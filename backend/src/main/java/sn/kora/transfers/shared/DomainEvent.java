package sn.kora.transfers.shared;

import java.time.Instant;

/** Événement de domaine publié par un module et enregistré dans l'outbox. */
public interface DomainEvent {

  Instant occurredAt();
}
