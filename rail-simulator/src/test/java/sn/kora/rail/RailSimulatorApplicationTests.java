package sn.kora.rail;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

@SpringBootTest(
    webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = {"rail.latency=0s", "rail.reject-rate=0", "rail.slow-rate=0", "rail.loss-rate=0"})
class RailSimulatorApplicationTests {

  @LocalServerPort
  int port;

  @Test
  @SuppressWarnings("unchecked")
  void paymentContract() {
    var client = RestClient.create("http://localhost:" + port);
    var orderId = UUID.randomUUID();
    var body = Map.of(
        "orderId", orderId, "transferId", UUID.randomUUID(), "debtorAccount", "SN-KORA-000123",
        "beneficiaryName", "Moustapha Fall", "destination", "SN-BICI-004211", "amountXof", 150_000,
        "channel", "INTERBANK");

    var sent = client.post().uri("/payments").contentType(MediaType.APPLICATION_JSON).body(body)
        .retrieve().body(Map.class);
    var status = client.get().uri("/payments/{id}", orderId).retrieve().body(Map.class);
    var unknown = client.get().uri("/payments/{id}", UUID.randomUUID())
        .exchange((req, res) -> res.getStatusCode().value());

    assertThat(sent).containsEntry("status", "SETTLED");
    assertThat(status).containsEntry("orderId", orderId.toString()).containsEntry("status", "SETTLED");
    assertThat(unknown).isEqualTo(404);
  }
}
