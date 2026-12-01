package sn.kora.transfers.approval.domain;

public enum RequestStatus {
  PENDING,
  APPROVED,
  REJECTED,
  EXPIRED,
  /** Virement rejeté ou annulé pendant l'attente : la demande n'a plus d'objet. */
  CLOSED
}
