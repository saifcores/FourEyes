package sn.kora.transfers.transfer.web;

import java.time.Instant;
import java.util.List;

import jakarta.annotation.Nullable;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferStatus;
import sn.kora.transfers.transfer.TransferView;
import sn.kora.transfers.transfer.application.CreateTransferCommand;
import sn.kora.transfers.transfer.application.TransferNotFoundException;
import sn.kora.transfers.transfer.application.TransferService;
import sn.kora.transfers.transfer.domain.TransitionRecord;

@RestController
@RequestMapping("/api/transfers")
class TransferController {

  record CreateTransferRequest(
      @NotBlank String debtorAccount,
      @NotBlank String beneficiaryId,
      @Positive long amountXof,
      @NotNull PaymentChannel channel,
      Boolean submit) {
  }

  record TransferResponse(
      String id, String makerId, String debtorAccount, String beneficiaryId, String beneficiaryName,
      long amountXof, PaymentChannel channel, TransferStatus status, @Nullable String rejectionReason,
      Instant createdAt, Instant updatedAt) {

    static TransferResponse of(TransferView view) {
      return new TransferResponse(
          view.id().toString(), view.makerId().value(), view.debtorAccount().value(), view.beneficiaryId(),
          view.beneficiaryName(), view.amount().amountXof(), view.channel(), view.status(),
          view.rejectionReason() == null ? null : view.rejectionReason().name(), view.createdAt(),
          view.updatedAt());
    }
  }

  record TransitionResponse(
      @Nullable TransferStatus from, TransferStatus to, String actor, @Nullable String reason, boolean accepted,
      Instant at) {

    static TransitionResponse of(TransitionRecord record) {
      return new TransitionResponse(
          record.from(), record.to(), record.actor().value(), record.reason(), record.accepted(), record.at());
    }
  }

  record TransferDetailsResponse(TransferResponse transfer, List<TransitionResponse> history) {
  }

  private final TransferService transfers;

  TransferController(TransferService transfers) {
    this.transfers = transfers;
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  TransferResponse create(
      @RequestHeader("Idempotency-Key") @Size(min = 8, max = 100) String idempotencyKey,
      @Valid @RequestBody CreateTransferRequest request,
      Authentication authentication) {
    var command = new CreateTransferCommand(
        idempotencyKey, actor(authentication), AccountNumber.of(request.debtorAccount()), request.beneficiaryId(),
        Money.xof(request.amountXof()), request.channel(), request.submit() == null || request.submit());
    return TransferResponse.of(transfers.create(command));
  }

  @GetMapping
  List<TransferResponse> search(
      @RequestParam(required = false) TransferStatus status,
      @RequestParam(defaultValue = "100") @Min(1) @Max(500) int limit,
      Authentication authentication) {
    var makerFilter = Access.isStaff(authentication) ? null : actor(authentication);
    return transfers.search(makerFilter, status, limit).stream().map(TransferResponse::of).toList();
  }

  @GetMapping("/{id}")
  TransferDetailsResponse details(@PathVariable String id, Authentication authentication) {
    var transferId = TransferId.of(id);
    var view = transfers.find(transferId)
        .filter(found -> Access.isStaff(authentication) || found.makerId().equals(actor(authentication)))
        .orElseThrow(() -> new TransferNotFoundException("Virement " + id));
    var history = transfers.history(transferId).stream().map(TransitionResponse::of).toList();
    return new TransferDetailsResponse(TransferResponse.of(view), history);
  }

  @PostMapping("/{id}/submit")
  TransferResponse submit(@PathVariable String id, Authentication authentication) {
    return TransferResponse.of(transfers.submit(TransferId.of(id), actor(authentication)));
  }

  @PostMapping("/{id}/cancel")
  TransferResponse cancel(@PathVariable String id, Authentication authentication) {
    return TransferResponse.of(transfers.cancel(TransferId.of(id), actor(authentication)));
  }

  private static UserId actor(Authentication authentication) {
    return UserId.of(authentication.getName());
  }
}
