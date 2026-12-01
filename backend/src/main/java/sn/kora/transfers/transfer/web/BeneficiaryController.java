package sn.kora.transfers.transfer.web;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.BeneficiaryView;
import sn.kora.transfers.transfer.application.TransferService;

@RestController
@RequestMapping("/api/beneficiaries")
class BeneficiaryController {

  record RegisterBeneficiaryRequest(
      @NotBlank @Size(max = 140) String name,
      @NotBlank @Size(max = 64) String destination,
      @NotNull PaymentChannel channel) {
  }

  record BeneficiaryResponse(String id, String name, String destination, PaymentChannel channel, Instant registeredAt) {

    static BeneficiaryResponse of(BeneficiaryView view) {
      return new BeneficiaryResponse(view.id(), view.name(), view.destination(), view.channel(), view.registeredAt());
    }
  }

  private final TransferService transfers;
  private final Clock clock;

  BeneficiaryController(TransferService transfers, Clock clock) {
    this.transfers = transfers;
    this.clock = clock;
  }

  @GetMapping
  List<BeneficiaryResponse> mine(Authentication authentication) {
    return transfers.beneficiariesOf(UserId.of(authentication.getName())).stream()
        .map(BeneficiaryResponse::of).toList();
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  BeneficiaryResponse register(@Valid @RequestBody RegisterBeneficiaryRequest request, Authentication authentication) {
    var view = transfers.registerBeneficiary(
        UserId.of(authentication.getName()), request.name(), request.destination(), request.channel(),
        Instant.now(clock));
    return BeneficiaryResponse.of(view);
  }
}
