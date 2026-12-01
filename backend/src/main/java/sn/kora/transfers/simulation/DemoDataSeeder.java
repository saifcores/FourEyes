package sn.kora.transfers.simulation;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferApi;

/** Comptes et bénéficiaires fictifs pour explorer l'API et le back-office. Ne s'exécute qu'une fois. */
@Component
@ConditionalOnBooleanProperty("kora.demo-data.enabled")
class DemoDataSeeder implements ApplicationRunner {

  static final AccountNumber AISSATOU_MAIN = AccountNumber.of("SN-KORA-000123");
  static final AccountNumber AISSATOU_SAVINGS = AccountNumber.of("SN-KORA-000124");
  static final AccountNumber KOFI_MAIN = AccountNumber.of("SN-KORA-000200");

  private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

  private final LedgerApi ledger;
  private final ScreeningApi screening;
  private final TransferApi transfers;
  private final Clock clock;

  DemoDataSeeder(LedgerApi ledger, ScreeningApi screening, TransferApi transfers, Clock clock) {
    this.ledger = ledger;
    this.screening = screening;
    this.transfers = transfers;
    this.clock = clock;
  }

  @Override
  @Transactional
  public void run(ApplicationArguments args) {
    if (ledger.findAccount(AISSATOU_MAIN).isPresent()) {
      return;
    }
    var aissatou = UserId.of("aissatou");
    var kofi = UserId.of("kofi");
    var longAgo = Instant.now(clock).minus(Duration.ofDays(30));

    open(AISSATOU_MAIN, aissatou, KycLevel.LEVEL_2, 50_000_000);
    open(AISSATOU_SAVINGS, aissatou, KycLevel.LEVEL_1, 1_500_000);
    open(KOFI_MAIN, kofi, KycLevel.LEVEL_2, 8_000_000);

    transfers.registerBeneficiary(aissatou, "Moustapha Fall", "SN-BICI-004211", PaymentChannel.INTERBANK, longAgo);
    transfers.registerBeneficiary(aissatou, "Awa Ndiaye", "+221770000001", PaymentChannel.MOBILE_MONEY, longAgo);
    transfers.registerBeneficiary(aissatou, "Kofi Mensah", KOFI_MAIN.value(), PaymentChannel.INTERNAL, longAgo);
    transfers.registerBeneficiary(aissatou, "Karim Noirvale", "SN-SGBS-009876", PaymentChannel.INTERBANK, longAgo);
    transfers.registerBeneficiary(kofi, "Aïssatou Diop", AISSATOU_MAIN.value(), PaymentChannel.INTERNAL, longAgo);
    log.info("Données de démonstration créées : comptes {}, {} et {}", AISSATOU_MAIN, AISSATOU_SAVINGS, KOFI_MAIN);
  }

  private void open(AccountNumber account, UserId owner, KycLevel kyc, long openingBalanceXof) {
    ledger.openCustomerAccount(account, Money.xof(openingBalanceXof));
    screening.registerAccountProfile(account, owner, kyc);
  }
}
