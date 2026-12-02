package sn.kora.transfers.simulation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferApi;

/**
 * Création en masse de clients fictifs pour le test de charge. Désactivé par défaut
 * ({@code kora.simulation.api-enabled}) : ouvrir des comptes n'est pas une opération du workflow.
 */
@RestController
@RequestMapping("/api/simulation")
@ConditionalOnBooleanProperty("kora.simulation.api-enabled")
class SimulationController {

  record OpenAccountsRequest(
      @NotBlank String owner,
      @NotNull KycLevel kycLevel,
      @PositiveOrZero long openingBalanceXof,
      @Min(1) @Max(1000) int count) {
  }

  record RegisterBeneficiaryRequest(
      @NotBlank String owner,
      @NotBlank @Size(max = 140) String name,
      @NotBlank @Size(max = 64) String destination,
      @NotNull PaymentChannel channel,
      @PositiveOrZero int ageDays) {
  }

  record BeneficiaryCreated(String id) {
  }

  private static final int FIRST_SIMULATED_ACCOUNT = 100_000;

  private final LedgerApi ledger;
  private final ScreeningApi screening;
  private final TransferApi transfers;
  private final Clock clock;

  SimulationController(LedgerApi ledger, ScreeningApi screening, TransferApi transfers, Clock clock) {
    this.ledger = ledger;
    this.screening = screening;
    this.transfers = transfers;
    this.clock = clock;
  }

  @PostMapping("/accounts")
  @ResponseStatus(HttpStatus.CREATED)
  @Transactional
  List<String> openAccounts(@Valid @RequestBody OpenAccountsRequest request) {
    var owner = UserId.of(request.owner());
    var opened = new ArrayList<String>(request.count());
    var candidate = FIRST_SIMULATED_ACCOUNT;
    while (opened.size() < request.count()) {
      var number = AccountNumber.of("SN-KORA-%06d".formatted(candidate++));
      if (ledger.findAccount(number).isPresent()) {
        continue;
      }
      ledger.openCustomerAccount(number, Money.xof(request.openingBalanceXof()));
      screening.registerAccountProfile(number, owner, request.kycLevel());
      opened.add(number.value());
    }
    return opened;
  }

  @PostMapping("/beneficiaries")
  @ResponseStatus(HttpStatus.CREATED)
  BeneficiaryCreated registerBeneficiary(@Valid @RequestBody RegisterBeneficiaryRequest request) {
    var registeredAt = Instant.now(clock).minus(Duration.ofDays(request.ageDays()));
    var beneficiary = transfers.registerBeneficiary(
        UserId.of(request.owner()), request.name(), request.destination(), request.channel(), registeredAt);
    return new BeneficiaryCreated(beneficiary.id());
  }
}
