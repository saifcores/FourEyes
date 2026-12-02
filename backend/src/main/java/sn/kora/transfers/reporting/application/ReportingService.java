package sn.kora.transfers.reporting.application;

import java.util.Map;

import jakarta.annotation.Nullable;

import org.springframework.stereotype.Service;

import sn.kora.transfers.approval.ApprovalApi;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.settlement.SettlementApi;
import sn.kora.transfers.transfer.TransferApi;
import sn.kora.transfers.transfer.TransferStatus;

/** Assemble les agrégats déjà calculés dans chaque schéma. Aucune requête ne joint deux schémas. */
@Service
public class ReportingService {

  private final TransferApi transfers;
  private final ApprovalApi approvals;
  private final ScreeningApi screening;
  private final SettlementApi settlement;

  public ReportingService(
      TransferApi transfers, ApprovalApi approvals, ScreeningApi screening, SettlementApi settlement) {
    this.transfers = transfers;
    this.approvals = approvals;
    this.screening = screening;
    this.settlement = settlement;
  }

  public DashboardView view() {
    var transfer = transfers.indicators();
    var approval = approvals.indicators();
    var settlementSnapshot = settlement.snapshot();
    return new DashboardView(
        transfer.volumesByStatus(), transfer.transfers(), transfer.automaticTransfers(), transfer.automaticRate(),
        transfer.medianAutomaticSeconds(), transfer.forbiddenTransitions(), approval.pendingRequests(),
        approval.selfApprovals(), approval.refusedSelfApprovals(), screening.casesInReview(),
        settlementSnapshot.unknownOrders(), settlementSnapshot.transitBalance().amountXof(),
        settlementSnapshot.openOrdersTotal().amountXof(), settlementSnapshot.difference().amountXof());
  }

  public record DashboardView(
      Map<TransferStatus, Long> volumesByStatus,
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
  }
}
