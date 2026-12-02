package sn.kora.transfers.settlement;

import sn.kora.transfers.shared.Money;

/**
 * Photo du règlement. L'écart est le solde du compte de transit moins le total des ordres encore ouverts
 * ({@code SENT} ou {@code UNKNOWN}).
 */
public record SettlementSnapshot(long unknownOrders, Money transitBalance, Money openOrdersTotal) {

  public Money difference() {
    return transitBalance.minus(openOrdersTotal);
  }
}
