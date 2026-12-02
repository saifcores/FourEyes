package sn.kora.transfers.approval.web;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import jakarta.annotation.Nullable;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.approval.application.ApprovalService;
import sn.kora.transfers.approval.domain.ApprovalRequest;
import sn.kora.transfers.approval.domain.CheckerRole;
import sn.kora.transfers.approval.domain.Decision;
import sn.kora.transfers.approval.domain.RequestStatus;
import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

@RestController
@RequestMapping("/api/approvals")
class ApprovalController {

  record DecisionRequest(@Size(max = 500) String comment) {
  }

  record DecisionResponse(
      String approverId, ApprovalLevel level, Decision.Verdict verdict, @Nullable String comment, Instant at) {

    static DecisionResponse of(Decision decision) {
      return new DecisionResponse(
          decision.approverId().value(), decision.level(), decision.verdict(), decision.comment(),
          decision.decidedAt());
    }
  }

  record ApprovalResponse(
      String transferId, String makerId, long amountXof, ApprovalLevel requiredLevel, @Nullable ApprovalLevel nextLevel,
      RequestStatus status, Instant createdAt, Instant expiresAt, List<DecisionResponse> decisions) {

    static ApprovalResponse of(ApprovalRequest request) {
      var next = request.status() == RequestStatus.PENDING ? request.nextLevel() : null;
      return new ApprovalResponse(
          request.transferId().toString(), request.makerId().value(), request.amount().amountXof(),
          request.requiredLevel(), next, request.status(), request.createdAt(), request.expiresAt(),
          request.decisions().stream().map(DecisionResponse::of).toList());
    }
  }

  private final ApprovalService approvals;

  ApprovalController(ApprovalService approvals) {
    this.approvals = approvals;
  }

  @GetMapping
  List<ApprovalResponse> list(
      @RequestParam(defaultValue = "PENDING") RequestStatus status,
      @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit) {
    return approvals.inStatus(status, limit).stream().map(ApprovalResponse::of).toList();
  }

  @PostMapping("/{transferId}/approve")
  ApprovalResponse approve(
      @PathVariable String transferId, @RequestBody(required = false) DecisionRequest request,
      Authentication authentication) {
    return ApprovalResponse.of(approvals.approve(
        TransferId.of(transferId), UserId.of(authentication.getName()), rolesOf(authentication), comment(request)));
  }

  @PostMapping("/{transferId}/reject")
  ApprovalResponse reject(
      @PathVariable String transferId, @RequestBody(required = false) DecisionRequest request,
      Authentication authentication) {
    return ApprovalResponse.of(approvals.reject(
        TransferId.of(transferId), UserId.of(authentication.getName()), rolesOf(authentication), comment(request)));
  }

  private static String comment(DecisionRequest request) {
    return request == null ? null : request.comment();
  }

  private static Set<CheckerRole> rolesOf(Authentication authentication) {
    var roles = EnumSet.noneOf(CheckerRole.class);
    authentication.getAuthorities().stream()
        .map(GrantedAuthority::getAuthority)
        .forEach(authority -> {
          for (var role : CheckerRole.values()) {
            if (authority.equals("ROLE_" + role.name())) {
              roles.add(role);
            }
          }
        });
    return roles;
  }
}
