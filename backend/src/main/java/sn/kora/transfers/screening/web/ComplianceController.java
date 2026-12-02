package sn.kora.transfers.screening.web;

import java.time.Instant;
import java.util.List;

import jakarta.annotation.Nullable;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.screening.application.ScreeningService;
import sn.kora.transfers.screening.domain.CaseStatus;
import sn.kora.transfers.screening.domain.ScreeningCase;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

@RestController
@RequestMapping("/api/compliance/cases")
class ComplianceController {

  record ReviewRequest(@NotBlank @Size(max = 500) String comment) {
  }

  record CaseResponse(
      String transferId, String makerId, String debtorAccount, long amountXof, String beneficiaryName,
      CaseStatus status, @Nullable String alertDetails, @Nullable String rejectionReason,
      @Nullable String reviewerId, @Nullable String reviewComment, Instant createdAt, @Nullable Instant decidedAt) {

    static CaseResponse of(ScreeningCase screeningCase) {
      return new CaseResponse(
          screeningCase.transferId().toString(), screeningCase.makerId().value(),
          screeningCase.debtorAccount().value(), screeningCase.amount().amountXof(),
          screeningCase.beneficiaryName(), screeningCase.status(), screeningCase.alertDetails(),
          screeningCase.rejectionReason() == null ? null : screeningCase.rejectionReason().name(),
          screeningCase.reviewerId() == null ? null : screeningCase.reviewerId().value(),
          screeningCase.reviewComment(), screeningCase.createdAt(), screeningCase.decidedAt());
    }
  }

  private final ScreeningService screening;

  ComplianceController(ScreeningService screening) {
    this.screening = screening;
  }

  @GetMapping
  List<CaseResponse> list(
      @RequestParam(defaultValue = "IN_REVIEW") CaseStatus status,
      @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
    return screening.casesIn(status, limit).stream().map(CaseResponse::of).toList();
  }

  @PostMapping("/{transferId}/clear")
  CaseResponse clear(
      @PathVariable String transferId, @Valid @RequestBody ReviewRequest request, Authentication authentication) {
    return CaseResponse.of(screening.clear(
        TransferId.of(transferId), UserId.of(authentication.getName()), request.comment()));
  }

  @PostMapping("/{transferId}/reject")
  CaseResponse reject(
      @PathVariable String transferId, @Valid @RequestBody ReviewRequest request, Authentication authentication) {
    return CaseResponse.of(screening.confirm(
        TransferId.of(transferId), UserId.of(authentication.getName()), request.comment()));
  }
}
