package sn.kora.transfers.approval.application;

import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import sn.kora.transfers.events.ScreeningCompleted;
import sn.kora.transfers.events.ScreeningOutcome;
import sn.kora.transfers.events.TransferCancelled;
import sn.kora.transfers.events.TransferRejected;

@Component
class ApprovalEventListeners {

  private final ApprovalService approvals;

  ApprovalEventListeners(ApprovalService approvals) {
    this.approvals = approvals;
  }

  @ApplicationModuleListener
  void on(ScreeningCompleted event) {
    if (event.outcome() == ScreeningOutcome.PASSED) {
      approvals.open(event);
    }
  }

  @ApplicationModuleListener
  void on(TransferRejected event) {
    approvals.close(event.transferId());
  }

  @ApplicationModuleListener
  void on(TransferCancelled event) {
    approvals.close(event.transferId());
  }

  @Scheduled(fixedDelayString = "${kora.approval.expiry-check-interval:PT1M}")
  void expireOverdueRequests() {
    approvals.expireOverdue();
  }
}
