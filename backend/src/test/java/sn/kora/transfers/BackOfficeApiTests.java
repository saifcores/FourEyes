package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.PaymentChannel;

/** Points d'entrée ajoutés pour le back-office : comptes du maker et spécification OpenAPI. */
class BackOfficeApiTests extends ScenarioSupport {

  @Test
  @SuppressWarnings("unchecked")
  void makerSeesBalancesAndTodaysLimitUsageOfOwnAccounts() {
    var account = openAccount(KycLevel.LEVEL_1, 1_500_000);
    var beneficiary = knownBeneficiary("Moustapha Fall", PaymentChannel.INTERBANK);
    var transferId = createTransfer(account, beneficiary, 300_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(transferId, "SETTLED");

    await().atMost(TIMEOUT).untilAsserted(() -> {
      List<Map<String, Object>> accounts = client("aissatou").get().uri("/api/accounts?limit=1000")
          .retrieve().body(List.class);
      assertThat(accounts).filteredOn(entry -> account.value().equals(entry.get("number"))).singleElement()
          .satisfies(entry -> {
            assertThat(entry.get("kycLevel")).isEqualTo("LEVEL_1");
            assertThat(((Number) entry.get("bookBalanceXof")).longValue()).isEqualTo(1_200_000);
            assertThat(((Number) entry.get("availableBalanceXof")).longValue()).isEqualTo(1_200_000);
            assertThat(((Number) entry.get("dailyLimitXof")).longValue()).isEqualTo(1_000_000);
            assertThat(((Number) entry.get("consumedTodayXof")).longValue()).isEqualTo(300_000);
          });
    });
  }

  @Test
  void accountsAreReservedToMakers() {
    assertThat(get("moussa", "/api/accounts").status()).isEqualTo(HttpStatus.FORBIDDEN);
  }

  @Test
  void openApiSpecificationIsPublic() {
    var spec = exchange(RestClient.create("http://localhost:" + port).get().uri("/v3/api-docs"));

    assertThat(spec.status()).isEqualTo(HttpStatus.OK);
    assertThat(spec.body().get("paths")).asString()
        .contains("/api/accounts", "/api/transfers", "/api/approvals/{transferId}/approve");
  }
}
