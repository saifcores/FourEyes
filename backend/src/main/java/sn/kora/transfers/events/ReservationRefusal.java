package sn.kora.transfers.events;

public enum ReservationRefusal {
  ACCOUNT_NOT_FOUND,
  NOT_A_CUSTOMER_ACCOUNT,
  ACCOUNT_BLOCKED,
  INSUFFICIENT_FUNDS;

  public RejectionReason toRejectionReason() {
    return switch (this) {
      case ACCOUNT_NOT_FOUND, NOT_A_CUSTOMER_ACCOUNT -> RejectionReason.UNKNOWN_ACCOUNT;
      case ACCOUNT_BLOCKED -> RejectionReason.ACCOUNT_BLOCKED;
      case INSUFFICIENT_FUNDS -> RejectionReason.INSUFFICIENT_FUNDS;
    };
  }
}
