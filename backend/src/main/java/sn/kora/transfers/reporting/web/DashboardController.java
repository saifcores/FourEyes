package sn.kora.transfers.reporting.web;

import java.util.List;
import java.util.Map;

import jakarta.annotation.Nullable;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.reporting.application.ReportingService;
import sn.kora.transfers.reporting.application.ReportingService.DashboardView;
import sn.kora.transfers.transfer.TransferStatus;

@RestController
@RequestMapping("/api/dashboard")
class DashboardController {

  record VolumeResponse(TransferStatus status, long count) {
  }

  record DashboardResponse(
      List<VolumeResponse> volumesByStatus,
      long transfers,
      long automaticTransfers,
      double automaticRate,
      @Nullable Double medianAutomaticSeconds,
      long forbiddenTransitions,
      long pendingApprovals,
      long selfApprovals,
      long refusedSelfApprovals,
      long openAlerts,
      long unknownOrders,
      long transitBalanceXof,
      long openOrdersTotalXof,
      long transitDifferenceXof) {

    static DashboardResponse of(DashboardView view) {
      var volumes = view.volumesByStatus().entrySet().stream()
          .sorted(Map.Entry.comparingByKey())
          .map(entry -> new VolumeResponse(entry.getKey(), entry.getValue()))
          .toList();
      return new DashboardResponse(
          volumes, view.transfers(), view.automaticTransfers(), view.automaticRate(),
          view.medianAutomaticSeconds(), view.forbiddenTransitions(), view.pendingApprovals(),
          view.selfApprovals(), view.refusedSelfApprovals(), view.openAlerts(), view.unknownOrders(),
          view.transitBalanceXof(), view.openOrdersTotalXof(), view.transitDifferenceXof());
    }
  }

  private final ReportingService reporting;

  DashboardController(ReportingService reporting) {
    this.reporting = reporting;
  }

  @GetMapping
  DashboardResponse dashboard() {
    return DashboardResponse.of(reporting.view());
  }
}
