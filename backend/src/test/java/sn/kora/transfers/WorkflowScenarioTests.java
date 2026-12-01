package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;

import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.ScreeningApi;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.TransferApi;

/** Scénarios 1 à 8 de l'étude de cas, de bout en bout par l'API HTTP. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"kora.demo-data.enabled=false"})
class WorkflowScenarioTests {

  private static final AtomicInteger ACCOUNTS = new AtomicInteger(600_001);
  private static final UserId AISSATOU = UserId.of("aissatou");
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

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

  record Response(HttpStatusCode status, Map<String, Object> body) {

    String field(String name) {
      return String.valueOf(body.get(name));
    }
  }

  @Test
  void scenario1_routineTransferIsApprovedAutomaticallyAndFundsAreHeld() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);

    var created = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey());

    assertThat(created.status().value()).isEqualTo(201);
    var transferId = created.field("id");
    awaitStatus(transferId, "APPROVED");
    assertThat(heldOn(account)).isEqualTo(150_000);
    var approval = approvalsIn("APPROVED").stream().filter(a -> transferId.equals(a.get("transferId"))).findFirst();
    assertThat(approval).hasValueSatisfying(a -> assertThat(a.get("requiredLevel")).isEqualTo("AUTO"));
  }

  @Test
  void scenario2_levelOneApprovalByAChecker() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Awa Ndiaye", PaymentChannel.MOBILE_MONEY);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.MOBILE_MONEY, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    var decision = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of("comment", "OK"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "APPROVED");
    assertThat(heldOn(account)).isEqualTo(2_000_000);
  }

  @Test
  void scenario3_doubleApprovalRequiresLevelOneThenLevelTwo() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Société Baobab SA", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 12_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    var levelTwoFirst = post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(levelTwoFirst.status().value()).isEqualTo(200);
    assertThat(levelTwoFirst.field("nextLevel")).isEqualTo("N2");
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");

    var sameCheckerAgain = post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(sameCheckerAgain.status().is4xxClientError()).isTrue();

    var levelOneCannotFinish = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(levelOneCannotFinish.status().value()).isEqualTo(403);
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
  }

  @Test
  void scenario3_levelOneThenLevelTwoSettlesTheApproval() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Société Baobab SA", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 12_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    assertThat(post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of()).status().value())
        .isEqualTo(200);
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
    assertThat(post("fatou", "/api/approvals/%s/approve".formatted(transferId), Map.of()).status().value())
        .isEqualTo(200);

    awaitStatus(transferId, "APPROVED");
    assertThat(heldOn(account)).isEqualTo(12_000_000);
  }

  @Test
  void scenario4_selfApprovalIsRefusedAndJournaled() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");

    var selfApproval = post("aissatou", "/api/approvals/%s/approve".formatted(transferId), Map.of());

    assertThat(selfApproval.status().value()).isEqualTo(403);
    assertThat(transferStatus(transferId)).isEqualTo("PENDING_APPROVAL");
    var journaled = jdbc.queryForList(
        "SELECT actor FROM approval.refused_attempt WHERE transfer_id = ?::uuid", String.class, transferId);
    assertThat(journaled).containsExactly("aissatou");
  }

  @Test
  void scenario5_insufficientFundsIsRejectedWithoutHold() {
    var account = openAccount(KycLevel.LEVEL_2, 100_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);

    var transferId = createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, newKey()).field("id");

    awaitStatus(transferId, "REJECTED");
    assertThat(transfer(transferId).field("rejectionReason")).isEqualTo("INSUFFICIENT_FUNDS");
    assertThat(heldOn(account)).isZero();
  }

  @Test
  void scenario6_dailyLimitIsEnforced() {
    var account = openAccount(KycLevel.LEVEL_1, 1_500_000);
    var beneficiary = knownBeneficiary("Awa Ndiaye", PaymentChannel.MOBILE_MONEY);

    var first = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");
    var second = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");
    awaitStatus(first, "APPROVED");
    awaitStatus(second, "APPROVED");
    var third = createTransfer(account, beneficiary, 400_000, PaymentChannel.MOBILE_MONEY, newKey()).field("id");

    awaitStatus(third, "REJECTED");
    assertThat(transfer(third).field("rejectionReason")).isEqualTo("DAILY_LIMIT_EXCEEDED");
    assertThat(heldOn(account)).isEqualTo(800_000);
  }

  @Test
  void scenario7_sanctionsAlertGoesToComplianceThenRejected() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Karim Noirvale", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 300_000, PaymentChannel.INTERBANK, newKey()).field("id");

    await().atMost(TIMEOUT).until(() -> complianceCases().stream()
        .anyMatch(c -> transferId.equals(c.get("transferId"))));
    awaitStatus(transferId, "PENDING_APPROVAL");
    assertThat(heldOn(account)).isZero();

    var decision = post("ibrahima", "/api/compliance/cases/%s/reject".formatted(transferId),
        Map.of("comment", "Correspondance confirmée avec la liste"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "REJECTED");
    assertThat(transfer(transferId).field("rejectionReason")).isEqualTo("COMPLIANCE_REJECTED");
    assertThat(heldOn(account)).isZero();
  }

  @Test
  void scenario7_clearedAlertResumesTheWorkflow() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Karim Noirvale", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 300_000, PaymentChannel.INTERBANK, newKey()).field("id");
    await().atMost(TIMEOUT).until(() -> complianceCases().stream()
        .anyMatch(c -> transferId.equals(c.get("transferId"))));

    var decision = post("ibrahima", "/api/compliance/cases/%s/clear".formatted(transferId),
        Map.of("comment", "Homonyme, pièce d'identité vérifiée"));

    assertThat(decision.status().value()).isEqualTo(200);
    awaitStatus(transferId, "APPROVED");
    assertThat(heldOn(account)).isEqualTo(300_000);
  }

  @Test
  void cancellationWhilePendingReleasesTheHold() {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 2_000_000, PaymentChannel.INTERBANK, newKey())
        .field("id");
    awaitStatus(transferId, "PENDING_APPROVAL");
    await().atMost(TIMEOUT).until(() -> heldOn(account) == 2_000_000);

    var cancelled = post("aissatou", "/api/transfers/%s/cancel".formatted(transferId), Map.of());

    assertThat(cancelled.field("status")).isEqualTo("CANCELLED");
    await().atMost(TIMEOUT).until(() -> heldOn(account) == 0);
    var lateApproval = post("moussa", "/api/approvals/%s/approve".formatted(transferId), Map.of());
    assertThat(lateApproval.status().value()).isEqualTo(409);
    assertThat(transferStatus(transferId)).isEqualTo("CANCELLED");
  }

  @Test
  void scenario7_complianceEndpointsAreReservedToAnalysts() {
    assertThat(get("moussa", "/api/compliance/cases").status().value()).isEqualTo(403);
  }

  @Test
  void scenario8_doubleSubmissionWithTheSameKeyCreatesASingleTransfer() throws Exception {
    var account = openAccount(KycLevel.LEVEL_2, 50_000_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var key = newKey();
    Callable<Response> submit = () -> createTransfer(account, beneficiary, 150_000, PaymentChannel.INTERBANK, key);

    List<Response> responses;
    try (var executor = Executors.newFixedThreadPool(8)) {
      responses = executor.invokeAll(java.util.Collections.nCopies(8, submit)).stream()
          .map(future -> {
            try {
              return future.get();
            } catch (Exception e) {
              throw new IllegalStateException(e);
            }
          })
          .toList();
    }

    assertThat(responses).allSatisfy(r -> assertThat(r.status().is2xxSuccessful()).isTrue());
    assertThat(responses.stream().map(r -> r.field("id")).distinct()).hasSize(1);
    var transferId = responses.getFirst().field("id");
    awaitStatus(transferId, "APPROVED");
    assertThat(heldOn(account)).isEqualTo(150_000);

    var sameKeyOtherAmount = createTransfer(account, beneficiary, 175_000, PaymentChannel.INTERBANK, key);
    assertThat(sameKeyOtherAmount.status().value()).isEqualTo(422);
  }

  private AccountNumber openAccount(KycLevel kyc, long balanceXof) {
    var account = AccountNumber.of("SN-KORA-%06d".formatted(ACCOUNTS.getAndIncrement()));
    ledger.openCustomerAccount(account, Money.xof(balanceXof));
    screening.registerAccountProfile(account, AISSATOU, kyc);
    return account;
  }

  private String knownBeneficiary(String name, PaymentChannel channel) {
    var destination = channel == PaymentChannel.MOBILE_MONEY ? "+221770000001" : "SN-BICI-004211";
    return transfers.registerBeneficiary(
        AISSATOU, name, destination, channel, Instant.now().minus(Duration.ofDays(30))).id();
  }

  private Response createTransfer(
      AccountNumber account, String beneficiaryId, long amountXof, PaymentChannel channel, String key) {
    var body = Map.of(
        "debtorAccount", account.value(),
        "beneficiaryId", beneficiaryId,
        "amountXof", amountXof,
        "channel", channel.name());
    return exchange(client("aissatou").post().uri("/api/transfers").header("Idempotency-Key", key)
        .contentType(MediaType.APPLICATION_JSON).body(body));
  }

  private Response post(String user, String path, Map<String, ?> body) {
    return exchange(client(user).post().uri(path).contentType(MediaType.APPLICATION_JSON).body(body));
  }

  private Response get(String user, String path) {
    return exchange(client(user).get().uri(path));
  }

  @SuppressWarnings("unchecked")
  private Response transfer(String transferId) {
    var details = get("aissatou", "/api/transfers/" + transferId);
    return new Response(details.status(), (Map<String, Object>) details.body().get("transfer"));
  }

  private String transferStatus(String transferId) {
    return transfer(transferId).field("status");
  }

  private void awaitStatus(String transferId, String expected) {
    await().atMost(TIMEOUT).pollInterval(Duration.ofMillis(100))
        .untilAsserted(() -> assertThat(transferStatus(transferId)).isEqualTo(expected));
  }

  private long heldOn(AccountNumber account) {
    return ledger.findAccount(account).orElseThrow().heldAmount().amountXof();
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> approvalsIn(String status) {
    return client("moussa").get().uri("/api/approvals?status={status}", status).retrieve().body(List.class);
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> complianceCases() {
    return client("ibrahima").get().uri("/api/compliance/cases").retrieve().body(List.class);
  }

  @SuppressWarnings("unchecked")
  private static Response exchange(RestClient.RequestHeadersSpec<?> request) {
    return request.exchange((req, res) -> new Response(res.getStatusCode(), res.bodyTo(Map.class)));
  }

  private RestClient client(String user) {
    return RestClient.builder()
        .baseUrl("http://localhost:" + port)
        .defaultHeaders(headers -> headers.setBasicAuth(user, "kora"))
        .build();
  }

  private static String newKey() {
    return "test-" + UUID.randomUUID();
  }
}
