package sn.kora.transfers.screening.domain;

public enum CaseStatus {
  /** Contrôles passés sans signal. */
  PASSED,
  /** Contrôle bloquant en échec. */
  BLOCKED,
  /** Alerte sanctions ou fraude, en attente de l'analyste conformité. */
  IN_REVIEW,
  /** Alerte levée par l'analyste. */
  CLEARED,
  /** Alerte confirmée : virement rejeté et déclaration simulée. */
  CONFIRMED
}
