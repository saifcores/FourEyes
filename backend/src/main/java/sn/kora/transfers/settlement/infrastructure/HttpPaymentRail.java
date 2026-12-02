package sn.kora.transfers.settlement.infrastructure;

import java.net.http.HttpClient;
import java.util.Locale;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import sn.kora.transfers.settlement.application.SettlementPorts;
import sn.kora.transfers.settlement.application.SettlementProperties;
import sn.kora.transfers.settlement.domain.PaymentOrder;
import sn.kora.transfers.settlement.domain.RailOutcome;

/**
 * Client HTTP du rail. Contrat du simulateur :
 * {@code POST /payments} (idempotent par {@code orderId}) et {@code GET /payments/{orderId}} (404 si inconnu).
 */
@Component
class HttpPaymentRail implements SettlementPorts.PaymentRail {

  record PaymentRequest(
      UUID orderId, UUID transferId, String debtorAccount, String beneficiaryName, String destination,
      long amountXof, String channel) {
  }

  record PaymentResponse(UUID orderId, String status, String reason) {
  }

  private static final int MAX_REASON_LENGTH = 40;

  private final RestClient client;

  HttpPaymentRail(SettlementProperties properties) {
    var httpClient = HttpClient.newBuilder().connectTimeout(properties.railTimeout()).build();
    var requestFactory = new JdkClientHttpRequestFactory(httpClient);
    requestFactory.setReadTimeout(properties.railTimeout());
    this.client = RestClient.builder()
        .baseUrl(properties.railBaseUrl().toString())
        .requestFactory(requestFactory)
        .build();
  }

  @Override
  public RailOutcome send(PaymentOrder order) {
    var request = new PaymentRequest(
        order.id(), order.transferId().value(), order.debtorAccount().value(), order.beneficiaryName(),
        order.destination(), order.amount().amountXof(), order.channel().name());
    try {
      return client.post().uri("/payments").contentType(MediaType.APPLICATION_JSON).body(request)
          .exchange((req, res) -> {
            if (res.getStatusCode().is2xxSuccessful()) {
              return outcomeOf(res.bodyTo(PaymentResponse.class));
            }
            if (res.getStatusCode().is4xxClientError()) {
              return new RailOutcome.Rejected("RAIL_REFUSED_" + res.getStatusCode().value());
            }
            return new RailOutcome.NoAnswer("RAIL_ERROR_" + res.getStatusCode().value());
          });
    } catch (RestClientException e) {
      return new RailOutcome.NoAnswer(causeOf(e));
    }
  }

  @Override
  public RailOutcome status(PaymentOrder order) {
    try {
      return client.get().uri("/payments/{orderId}", order.id())
          .exchange((req, res) -> {
            if (res.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
              return new RailOutcome.NotFound();
            }
            if (res.getStatusCode().is2xxSuccessful()) {
              return outcomeOf(res.bodyTo(PaymentResponse.class));
            }
            return new RailOutcome.NoAnswer("RAIL_ERROR_" + res.getStatusCode().value());
          });
    } catch (RestClientException e) {
      return new RailOutcome.NoAnswer(causeOf(e));
    }
  }

  private static RailOutcome outcomeOf(PaymentResponse response) {
    if (response == null || response.status() == null) {
      return new RailOutcome.NoAnswer("RAIL_EMPTY_RESPONSE");
    }
    return switch (response.status()) {
      case "SETTLED" -> new RailOutcome.Settled();
      case "REJECTED" -> new RailOutcome.Rejected(code(response.reason()));
      case "PENDING" -> new RailOutcome.Pending();
      default -> new RailOutcome.NoAnswer("RAIL_UNEXPECTED_STATUS");
    };
  }

  private static String code(String reason) {
    if (reason == null || reason.isBlank()) {
      return "RAIL_REJECTED";
    }
    var normalized = reason.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "_");
    return normalized.length() <= MAX_REASON_LENGTH ? normalized : normalized.substring(0, MAX_REASON_LENGTH);
  }

  private static String causeOf(RestClientException e) {
    var root = e.getMostSpecificCause();
    return root instanceof java.net.http.HttpTimeoutException || root instanceof java.net.SocketTimeoutException
        ? "RAIL_TIMEOUT"
        : "RAIL_UNREACHABLE";
  }
}
