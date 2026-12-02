package sn.kora.transfers;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/**
 * Rail de paiement en mémoire, même contrat que {@code rail-simulator}. Le comportement dépend de la
 * destination : {@code CLOSED} rejeté, {@code SLOW} réglé mais réponse après le timeout, {@code LOST}
 * jamais enregistré, sinon réglé.
 */
public final class FakeRail {

  public static final Duration SLOW_RESPONSE = Duration.ofSeconds(3);

  private static final FakeRail INSTANCE = start();

  private final HttpServer server;
  private final JsonMapper json = JsonMapper.builder().build();
  private final Map<UUID, Map<String, Object>> payments = new ConcurrentHashMap<>();
  private final Map<UUID, AtomicInteger> submissions = new ConcurrentHashMap<>();

  private FakeRail(HttpServer server) {
    this.server = server;
  }

  public static FakeRail instance() {
    return INSTANCE;
  }

  public String baseUrl() {
    return "http://localhost:" + server.getAddress().getPort();
  }

  /** Nombre d'envois reçus pour un ordre, y compris les ordres « perdus ». */
  public int submissionsOf(UUID orderId) {
    var count = submissions.get(orderId);
    return count == null ? 0 : count.get();
  }

  private static FakeRail start() {
    try {
      var server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
      server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
      var rail = new FakeRail(server);
      server.createContext("/payments", rail::handle);
      server.start();
      return rail;
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private void handle(HttpExchange exchange) throws IOException {
    try (exchange) {
      if ("POST".equals(exchange.getRequestMethod())) {
        submit(exchange);
      } else {
        status(exchange);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  @SuppressWarnings("unchecked")
  private void submit(HttpExchange exchange) throws IOException, InterruptedException {
    var request = (Map<String, Object>) json.readValue(exchange.getRequestBody(), Map.class);
    var orderId = UUID.fromString((String) request.get("orderId"));
    var destination = (String) request.get("destination");
    submissions.computeIfAbsent(orderId, id -> new AtomicInteger()).incrementAndGet();

    if (destination.contains("LOST")) {
      Thread.sleep(SLOW_RESPONSE);
      return;
    }
    var payment = payments.computeIfAbsent(orderId, id -> destination.contains("CLOSED")
        ? Map.of("orderId", id.toString(), "status", "REJECTED", "reason", "ACCOUNT_CLOSED")
        : Map.of("orderId", id.toString(), "status", "SETTLED"));
    if (destination.contains("SLOW")) {
      Thread.sleep(SLOW_RESPONSE);
    }
    respond(exchange, 200, payment);
  }

  private void status(HttpExchange exchange) throws IOException {
    var path = exchange.getRequestURI().getPath();
    var orderId = UUID.fromString(path.substring(path.lastIndexOf('/') + 1));
    var payment = payments.get(orderId);
    if (payment == null) {
      respond(exchange, 404, Map.of("orderId", orderId.toString()));
    } else {
      respond(exchange, 200, payment);
    }
  }

  private void respond(HttpExchange exchange, int status, Map<String, Object> body) throws IOException {
    var bytes = json.writeValueAsString(body).getBytes(StandardCharsets.UTF_8);
    exchange.getResponseHeaders().set("Content-Type", "application/json");
    exchange.sendResponseHeaders(status, bytes.length);
    exchange.getResponseBody().write(bytes);
  }
}
