package sn.kora.transfers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.PaymentChannel;

/** Agrégats du tableau de bord : volumes et taux de traitement automatique, sans charger les virements. */
class DashboardApiTests extends ScenarioSupport {

  @Test
  void dashboardRequiresAuthentication() {
    var status = RestClient.create("http://localhost:" + port).get().uri("/api/dashboard")
        .exchange((request, response) -> response.getStatusCode());

    assertThat(status).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void openApiDocumentsTheDashboard() {
    var spec = exchange(RestClient.create("http://localhost:" + port).get().uri("/v3/api-docs"));

    assertThat(spec.status()).isEqualTo(HttpStatus.OK);
    assertThat(spec.body().get("paths")).asString().contains("/api/dashboard");
  }

  @Test
  @SuppressWarnings("unchecked")
  void settledAutomaticTransfersIncreaseTheStraightThroughCounts() {
    var before = dashboard();
    var account = openAccount(KycLevel.LEVEL_2, 5_000_000);
    var beneficiary = knownBeneficiary("Awa Diop", PaymentChannel.INTERBANK);
    var first = createTransfer(account, beneficiary, 100_000, PaymentChannel.INTERBANK, newKey()).field("id");
    var second = createTransfer(account, beneficiary, 120_000, PaymentChannel.INTERBANK, newKey()).field("id");
    awaitStatus(first, "SETTLED");
    awaitStatus(second, "SETTLED");

    var after = dashboard();
    assertThat(number(after, "transfers")).isEqualTo(number(before, "transfers") + 2);
    assertThat(number(after, "automaticTransfers")).isEqualTo(number(before, "automaticTransfers") + 2);
    assertThat(number(after, "forbiddenTransitions")).isZero();
    assertThat(number(after, "selfApprovals")).isZero();
    assertThat(volume(after, "SETTLED")).isEqualTo(volume(before, "SETTLED") + 2);
    var transfers = number(after, "transfers");
    var automatic = number(after, "automaticTransfers");
    assertThat(((Number) after.get("automaticRate")).doubleValue())
        .isCloseTo(automatic / (double) transfers, within(1e-9));
    assertThat(((Number) after.get("medianAutomaticSeconds")).doubleValue()).isGreaterThanOrEqualTo(0d);
  }

  private Map<String, Object> dashboard() {
    var response = get("aissatou", "/api/dashboard");
    assertThat(response.status()).as(String.valueOf(response.body())).isEqualTo(HttpStatus.OK);
    return response.body();
  }

  private static long number(Map<String, Object> body, String field) {
    return ((Number) body.get(field)).longValue();
  }

  private static long volume(Map<String, Object> body, String status) {
    var volumes = (List<Map<String, Object>>) body.get("volumesByStatus");
    return volumes.stream()
        .filter(entry -> status.equals(entry.get("status")))
        .map(entry -> ((Number) entry.get("count")).longValue())
        .findFirst()
        .orElse(0L);
  }
}
