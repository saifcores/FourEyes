package sn.kora.transfers.ledger.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import sn.kora.transfers.events.PaymentFailed;
import sn.kora.transfers.events.PaymentOrderSent;
import sn.kora.transfers.events.PaymentSettled;
import sn.kora.transfers.events.ScreeningCompleted;
import sn.kora.transfers.events.ScreeningOutcome;
import sn.kora.transfers.events.TransferCancelled;
import sn.kora.transfers.events.TransferFundsReleaseRequested;
import sn.kora.transfers.events.TransferRejected;

@Component
class LedgerEventListeners {

  private final LedgerService ledger;

  LedgerEventListeners(LedgerService ledger) {
    this.ledger = ledger;
  }

  @ApplicationModuleListener
  void on(ScreeningCompleted event) {
    if (event.outcome() == ScreeningOutcome.PASSED) {
      ledger.reserve(event.transferId(), event.debtorAccount(), event.amount());
    }
  }

  @ApplicationModuleListener
  void on(TransferRejected event) {
    ledger.release(event.transferId());
  }

  @ApplicationModuleListener
  void on(TransferCancelled event) {
    ledger.release(event.transferId());
  }

  @ApplicationModuleListener
  void on(TransferFundsReleaseRequested event) {
    ledger.release(event.transferId());
  }

  @ApplicationModuleListener
  void on(PaymentOrderSent event) {
    ledger.capture(event.transferId());
  }

  @ApplicationModuleListener
  void on(PaymentSettled event) {
    ledger.settle(event.transferId(), event.channel());
  }

  @ApplicationModuleListener
  void on(PaymentFailed event) {
    ledger.reverse(event.transferId());
  }
}
