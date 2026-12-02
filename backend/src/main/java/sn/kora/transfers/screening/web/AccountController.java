package sn.kora.transfers.screening.web;

import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.transfers.ledger.AccountStatus;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.application.AccountOverview;
import sn.kora.transfers.screening.application.ScreeningService;
import sn.kora.transfers.shared.UserId;

@RestController
@RequestMapping("/api/accounts")
class AccountController {

  record AccountResponse(
      String number, KycLevel kycLevel, AccountStatus status, long bookBalanceXof, long heldXof,
      long availableBalanceXof, long dailyLimitXof, long consumedTodayXof) {

    static AccountResponse of(AccountOverview overview) {
      var account = overview.account();
      return new AccountResponse(
          account.number().value(), overview.profile().kycLevel(), account.status(),
          account.bookBalance().amountXof(), account.heldAmount().amountXof(),
          account.availableBalance().amountXof(), overview.dailyLimit().amountXof(),
          overview.consumedToday().amountXof());
    }
  }

  private final ScreeningService screening;

  AccountController(ScreeningService screening) {
    this.screening = screening;
  }

  @GetMapping
  List<AccountResponse> mine(
      @RequestParam(defaultValue = "200") @Min(1) @Max(1000) int limit, Authentication authentication) {
    return screening.accountsOf(UserId.of(authentication.getName()), limit).stream()
        .map(AccountResponse::of).toList();
  }
}
