package sn.kora.transfers.settlement.domain;

public enum OrderStatus {
  SENT,
  UNKNOWN,
  SETTLED,
  FAILED;

  public boolean isFinal() {
    return this == SETTLED || this == FAILED;
  }
}
