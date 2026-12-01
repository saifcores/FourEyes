package sn.kora.transfers.events;

/** Motif de rejet d'un virement, affiché au client et à l'audit. */
public enum RejectionReason {
  INVALID_FORMAT,
  UNKNOWN_ACCOUNT,
  ACCOUNT_NOT_OWNED,
  ACCOUNT_BLOCKED,
  INSUFFICIENT_FUNDS,
  DAILY_LIMIT_EXCEEDED,
  COMPLIANCE_REJECTED,
  APPROVAL_REJECTED,
  APPROVAL_EXPIRED
}
