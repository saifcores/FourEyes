package sn.kora.transfers.transfer;

public enum TransferStatus {
  DRAFT,
  SUBMITTED,
  PENDING_APPROVAL,
  APPROVED,
  PROCESSING,
  SETTLED,
  FAILED,
  UNKNOWN,
  REJECTED,
  CANCELLED;

  public boolean isFinal() {
    return this == SETTLED || this == FAILED || this == REJECTED || this == CANCELLED;
  }
}
