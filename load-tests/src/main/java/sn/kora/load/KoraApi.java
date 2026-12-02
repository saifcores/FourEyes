package sn.kora.load;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** Client HTTP minimal de l'API Kora et du simulateur de rail. Mot de passe commun : {@code kora}. */
final class KoraApi {

  record Response(int status, Map<String, Object> body) {

    boolean ok() {
      return status >= 200 && status < 300;
    }

    String field(String name) {
      return body == null ? null : (String) body.get(name);
    }
  }

  private static final TypeReference<Map<String, Object>> OBJECT = new TypeReference<>() {
  };
  private static final TypeReference<List<Map<String, Object>>> LIST = new TypeReference<>() {
  };

  private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
  private final JsonMapper json = JsonMapper.builder().build();
  private final String apiUrl;
  private final String railUrl;

  KoraApi(String apiUrl, String railUrl) {
    this.apiUrl = apiUrl;
    this.railUrl = railUrl;
  }

  void awaitHealthy(Duration timeout) throws InterruptedException {
    var deadline = System.nanoTime() + timeout.toNanos();
    var request = HttpRequest.newBuilder(URI.create(apiUrl + "/actuator/health")).GET().build();
    while (System.nanoTime() < deadline) {
      try {
        if (http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode() == 200) {
          return;
        }
      } catch (IOException notYetUp) {
        // l'API démarre encore
      }
      Thread.sleep(2_000);
    }
    throw new IllegalStateException("API indisponible après " + timeout);
  }

  Response createTransfer(String maker, String key, String account, String beneficiaryId, long amountXof,
                          String channel) throws IOException, InterruptedException {
    var body = Map.of(
        "debtorAccount", account, "beneficiaryId", beneficiaryId, "amountXof", amountXof, "channel", channel);
    var request = post(maker, "/api/transfers", body).header("Idempotency-Key", key).build();
    return send(request);
  }

  Response registerBeneficiary(String maker, String name, String destination, String channel)
      throws IOException, InterruptedException {
    return send(post(maker, "/api/beneficiaries",
        Map.of("name", name, "destination", destination, "channel", channel)).build());
  }

  List<String> openAccounts(String owner, String kyc, long balanceXof, int count)
      throws IOException, InterruptedException {
    var request = post("mamadou", "/api/simulation/accounts",
        Map.of("owner", owner, "kycLevel", kyc, "openingBalanceXof", balanceXof, "count", count)).build();
    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
    requireSuccess(response);
    return json.readValue(response.body(), new TypeReference<List<String>>() {
    });
  }

  String registerAgedBeneficiary(String owner, String name, String destination, String channel, int ageDays)
      throws IOException, InterruptedException {
    var response = send(post("mamadou", "/api/simulation/beneficiaries", Map.of(
        "owner", owner, "name", name, "destination", destination, "channel", channel, "ageDays", ageDays)).build());
    if (!response.ok()) {
      throw new IllegalStateException("Bénéficiaire non créé : " + response);
    }
    return response.field("id");
  }

  List<Map<String, Object>> pendingApprovals(String checker) throws IOException, InterruptedException {
    return list(get(checker, apiUrl + "/api/approvals?status=PENDING&limit=500"));
  }

  List<Map<String, Object>> casesInReview(String analyst) throws IOException, InterruptedException {
    return list(get(analyst, apiUrl + "/api/compliance/cases?status=IN_REVIEW&limit=500"));
  }

  Response decide(String user, String path, String comment) throws IOException, InterruptedException {
    return send(post(user, path, Map.of("comment", comment)).build());
  }

  Response reconcile() throws IOException, InterruptedException {
    return send(post("mamadou", "/api/settlement/reconciliation", Map.of()).build());
  }

  Map<String, Object> railStats() throws IOException, InterruptedException {
    var response = http.send(HttpRequest.newBuilder(URI.create(railUrl + "/payments/stats")).GET().build(),
        HttpResponse.BodyHandlers.ofString());
    requireSuccess(response);
    return json.readValue(response.body(), OBJECT);
  }

  private HttpRequest.Builder post(String user, String path, Object body) {
    return HttpRequest.newBuilder(URI.create(apiUrl + path))
        .timeout(Duration.ofSeconds(30))
        .header("Authorization", basic(user))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
  }

  private HttpRequest get(String user, String url) {
    return HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(30))
        .header("Authorization", basic(user))
        .GET()
        .build();
  }

  private Response send(HttpRequest request) throws IOException, InterruptedException {
    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
    var body = response.body() == null || response.body().isBlank() ? null : json.readValue(response.body(), OBJECT);
    return new Response(response.statusCode(), body);
  }

  private List<Map<String, Object>> list(HttpRequest request) throws IOException, InterruptedException {
    var response = http.send(request, HttpResponse.BodyHandlers.ofString());
    requireSuccess(response);
    return json.readValue(response.body(), LIST);
  }

  private static void requireSuccess(HttpResponse<String> response) {
    if (response.statusCode() / 100 != 2) {
      throw new IllegalStateException("HTTP %d sur %s : %s".formatted(
          response.statusCode(), response.uri(), response.body()));
    }
  }

  private static String basic(String user) {
    return "Basic " + Base64.getEncoder().encodeToString((user + ":kora").getBytes(StandardCharsets.UTF_8));
  }
}
