package sn.kora.transfers.settlement.application;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import sn.kora.transfers.settlement.domain.OrderStatus;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.settlement.domain.RailOutcome;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

public final class SettlementPorts {

  private SettlementPorts() {
  }

  public interface PaymentOrders {

    Optional<PaymentOrder> find(TransferId transferId);

    Optional<PaymentOrder> lock(TransferId transferId);

    List<PaymentOrder> findByStatus(OrderStatus status, int limit);

    /** Ordres {@code SENT} ou {@code UNKNOWN} envoyés avant {@code sentBefore}. */
    List<TransferId> awaitingResolution(Instant sentBefore, int limit);

    /** Montant total des ordres {@code SENT} ou {@code UNKNOWN}. */
    Money openTotal();

    long countByStatus(OrderStatus status);

    void insert(PaymentOrder order);

    void update(PaymentOrder order);
  }

  /** Rail de paiement externe. Les implémentations ne lèvent pas d'exception : tout échec est un résultat. */
  public interface PaymentRail {

    RailOutcome send(PaymentOrder order);

    RailOutcome status(PaymentOrder order);
  }
}
