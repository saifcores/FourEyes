package sn.kora.transfers.settlement.application;

import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import sn.kora.transfers.events.TransferApproved;

@Component
class SettlementEventListeners {

  private final SettlementService settlement;

  SettlementEventListeners(SettlementService settlement) {
    this.settlement = settlement;
  }

  /**
   * Volontairement sans {@code @ApplicationModuleListener} : celui-ci ouvrirait une transaction pendant tout
   * l'appel au rail, alors que l'ordre {@code SENT} doit être validé avant l'envoi (ADR-0006).
   */
  @Async
  @TransactionalEventListener
  void on(TransferApproved event) {
    settlement.execute(event);
  }

  @Scheduled(
      initialDelayString = "${kora.settlement.reconciliation-interval:PT30S}",
      fixedDelayString = "${kora.settlement.reconciliation-interval:PT30S}")
  void reconcilePeriodically() {
    settlement.reconcile();
  }
}
