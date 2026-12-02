package sn.kora.transfers.settlement.domain;

/** Réponse du rail à un envoi ou à une demande de statut. */
public sealed interface RailOutcome {

  record Settled() implements RailOutcome {
  }

  record Rejected(String reason) implements RailOutcome {
  }

  /** Ordre reçu par le rail mais pas encore traité. */
  record Pending() implements RailOutcome {
  }

  /** Le rail ne connaît pas l'ordre : il ne l'a jamais reçu. */
  record NotFound() implements RailOutcome {
  }

  /** Timeout ou erreur réseau : on ne sait pas si le rail a reçu l'ordre. */
  record NoAnswer(String cause) implements RailOutcome {
  }
}
