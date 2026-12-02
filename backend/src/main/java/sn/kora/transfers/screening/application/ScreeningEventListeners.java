package sn.kora.transfers.screening.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Component;

import sn.kora.transfers.events.PaymentFailed;
import sn.kora.transfers.events.TransferCancelled;
import sn.kora.transfers.events.TransferRejected;
import sn.kora.transfers.events.TransferSubmitted;

@Component
class ScreeningEventListeners {

  private final ScreeningService screening;

  ScreeningEventListeners(ScreeningService screening) {
    this.screening = screening;
  }

  @ApplicationModuleListener
  void on(TransferSubmitted event) {
    screening.screen(event);
  }

  @ApplicationModuleListener
  void on(TransferRejected event) {
    screening.releaseLimit(event.transferId());
  }

  @ApplicationModuleListener
  void on(TransferCancelled event) {
    screening.releaseLimit(event.transferId());
  }

  @ApplicationModuleListener
  void on(PaymentFailed event) {
    screening.releaseLimit(event.transferId());
  }
}
