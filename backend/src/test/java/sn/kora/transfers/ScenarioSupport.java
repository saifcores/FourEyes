package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.client.RestClient;

import sn.kora.transfers.ledger.AccountSnapshot;
import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferApi;

/** Contexte complet, API HTTP réelle et rail simulé en mémoire ({@link FakeRail}). */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {
        "kora.demo-data.enabled=false",
        "kora.settlement.rail-timeout=1s",
        "kora.settlement.reconciliation-grace-period=2s",
        "kora.settlement.reconciliation-interval=1h"})
abstract class ScenarioSupport {

  static final UserId AISSATOU = UserId.of("aissatou");
  static final Duration TIMEOUT = Duration.ofSeconds(10);

  private static final AtomicInteger ACCOUNTS = new AtomicInteger(600_001);

  @LocalServerPort
  int port;

  @Autowired
  LedgerApi ledger;

  @Autowired
  ScreeningApi screening;

  @Autowired
  TransferApi transfers;

  @Autowired
  JdbcTemplate jdbc;

  @DynamicPropertySource
  static void rail(DynamicPropertyRegistry registry) {
    registry.add("kora.settlement.rail-base-url", () -> FakeRail.instance().baseUrl());
  }

  record Response(HttpStatusCode status, Map<String, Object> body) {

    String field(String name) {
      return String.valueOf(body.get(name));
    }
  }

  AccountNumber openAccount(KycLevel kyc, long balanceXof) {
    var account = AccountNumber.of("SN-KORA-%06d".formatted(ACCOUNTS.getAndIncrement()));
    ledger.openCustomerAccount(account, Money.xof(balanceXof));
    screening.registerAccountProfile(account, AISSATOU, kyc);
    return account;
  }

  String knownBeneficiary(String name, PaymentChannel channel) {
    var destination = channel == PaymentChannel.MOBILE_MONEY ? "+221770000001" : "SN-BICI-004211";
    return knownBeneficiary(name, channel, destination);
  }

  String knownBeneficiary(String name, PaymentChannel channel, String destination) {
    return transfers.registerBeneficiary(
        AISSATOU, name, destination, channel, Instant.now().minus(Duration.ofDays(30))).id();
  }

  Response createTransfer(
      AccountNumber account, String beneficiaryId, long amountXof, PaymentChannel channel, String key) {
    var body = Map.of(
        "debtorAccount", account.value(),
        "beneficiaryId", beneficiaryId,
        "amountXof", amountXof,
        "channel", channel.name());
    return exchange(client("aissatou").post().uri("/api/transfers").header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON).body(body));
  }

  Response post(String user, String path, Map<String, ?> body) {
    return exchange(client(user).post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body));
  }

  Response get(String user, String path) {
    return exchange(client(user).get().uri(path));
  }

  @SuppressWarnings("unchecked")
  Response transfer(String transferId) {
    var details = get("aissatou", "/api/transfers/" + transferId);
    return new Response(details.status(), (Map<String, Object>) details.body().get("transfer"));
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> history(String transferId) {
    return (List<Map<String, Object>>) get("aissatou", "/api/transfers/" + transferId).body().get("history");
  }

  String transferStatus(String transferId) {
    return transfer(transferId).field("status");
  }

  void awaitStatus(String transferId, String expected) {
    await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(100))
        .untilAsserted(() -> assertThat(transferStatus(transferId)).isEqualTo(expected));
  }

  AccountSnapshot accountOf(AccountNumber account) {
    return ledger.findAccount(account).orElseThrow();
  }

  long heldOn(AccountNumber account) {
    return accountOf(account).heldAmount().amountXof();
  }

  long bookBalanceOf(AccountNumber account) {
    return accountOf(account).bookBalance().amountXof();
  }

  /** Attend que le ledger ait appliqué toutes les écritures attendues pour le compte. */
  void awaitBalances(AccountNumber account, long bookXof, long heldXof) {
    await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(100)).untilAsserted(() -> {
      assertThat(bookBalanceOf(account)).isEqualTo(bookXof);
      assertThat(heldOn(account)).isEqualTo(heldXof);
    });
  }

  List<String> journalTypes(String transferId) {
    return jdbc.queryForList(
        "SELECT type FROM ledger.journal WHERE transfer_id = ?::uuid ORDER BY posted_at", String.class, transferId);
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> approvalsIn(String status) {
    return client("moussa").get().uri("/api/approvals?status={status}", status).retrieve().body(List.class);
  }

  @SuppressWarnings("unchecked")
  List<Map<String, Object>> complianceCases() {
    return client("ibrahima").get().uri("/api/compliance/cases").retrieve().body(List.class);
  }

  @SuppressWarnings("unchecked")
  static Response exchange(RestClient.RequestHeadersSpec<?> request) {
    return request.exchange((req, res) -> new Response(res.getStatusCode(), res.bodyTo(Map.class)));
  }

  RestClient client(String user) {
    return RestClient.builder()
        .baseUrl("http://localhost:" + port)
        .defaultHeaders(headers -> headers.setBasicAuth(user, "kora"))
        .build();
  }

  static String newKey() {
    return "test-" + UUID.randomUUID();
  }
}
