package sn.kora.transfers.settlement.web;

import java.time.Instant;
import java.util.List;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.settlement.application.ReconciliationReport;
import sn.kora.transfers.settlement.application.SettlementService;
import sn.kora.transfers.settlement.domain.OrderStatus;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.shared.BusinessRuleException;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

@RestController
@RequestMapping("/api/settlement")
class SettlementController {

  record OrderResponse(
      String orderId, String transferId, long amountXof, PaymentChannel channel, OrderStatus status,
      @Nullable String failureReason, boolean resolvedByReconciliation, Instant sentAt,
      @Nullable Instant resolvedAt) {

    static OrderResponse of(PaymentOrder order) {
      return new OrderResponse(
          order.id().toString(), order.transferId().toString(), order.amount().amountXof(), order.channel(),
          order.status(), order.failureReason(), order.resolvedByReconciliation(), order.sentAt(),
          order.resolvedAt());
    }
  }

  record ReportResponse(
      Instant ranAt, int checked, int settled, int failed, int stillOpen, long transitBalanceXof,
      long openOrdersTotalXof, long differenceXof) {

    static ReportResponse of(ReconciliationReport report) {
      return new ReportResponse(
          report.ranAt(), report.checked(), report.settled(), report.failed(), report.stillOpen(),
          report.transitBalance().amountXof(), report.openOrdersTotal().amountXof(),
          report.difference().amountXof());
    }
  }

  private final SettlementService settlement;

  SettlementController(SettlementService settlement) {
    this.settlement = settlement;
  }

  @GetMapping("/orders")
  List<OrderResponse> list(
      @RequestParam(defaultValue = "UNKNOWN") OrderStatus status,
      @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
    return settlement.inStatus(status, limit).stream().map(OrderResponse::of).toList();
  }

  @GetMapping("/orders/{transferId}")
  OrderResponse order(@PathVariable String transferId) {
    return settlement.find(TransferId.of(transferId)).map(OrderResponse::of)
        .orElseThrow(() -> new BusinessRuleException(
            BusinessRuleException.Kind.NOT_FOUND, "NOT_FOUND", "Aucun ordre pour le virement " + transferId));
  }

  @PostMapping("/reconciliation")
  ReportResponse reconcile() {
    return ReportResponse.of(settlement.reconcile());
  }
}
