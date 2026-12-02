package sn.kora.rail;

import java.time.Duration;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import sn.kora.rail.PaymentRegistry.Behavior;
import sn.kora.rail.PaymentRegistry.Payment;
import sn.kora.rail.PaymentRegistry.PaymentRequest;
import sn.kora.rail.PaymentRegistry.Stats;

@RestController
@RequestMapping("/payments")
class PaymentController {

  record PaymentResponse(UUID orderId, String status, String reason) {

    static PaymentResponse of(Payment payment) {
      return new PaymentResponse(payment.orderId(), payment.status().name(), payment.reason());
    }
  }

  private final PaymentRegistry registry;
  private final RailProperties properties;

  PaymentController(PaymentRegistry registry, RailProperties properties) {
    this.registry = registry;
    this.properties = properties;
  }

  @PostMapping
  ResponseEntity<PaymentResponse> submit(@RequestBody PaymentRequest request) throws InterruptedException {
    if (request.orderId() == null || request.destination() == null || request.amountXof() <= 0) {
      return ResponseEntity.badRequest().build();
    }
    var receipt = registry.receive(request);
    var delay = receipt.behavior() == Behavior.SLOW || receipt.behavior() == Behavior.LOST
        ? properties.slowDelay()
        : properties.latency();
    pause(delay);
    if (receipt.payment() == null) {
      return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT).build();
    }
    return ResponseEntity.ok(PaymentResponse.of(receipt.payment()));
  }

  @GetMapping("/{orderId}")
  ResponseEntity<PaymentResponse> status(@PathVariable UUID orderId) {
    return registry.find(orderId)
        .map(payment -> ResponseEntity.ok(PaymentResponse.of(payment)))
        .orElseGet(() -> ResponseEntity.notFound().build());
  }

  @GetMapping("/stats")
  Stats stats() {
    return registry.stats();
  }

  private static void pause(Duration delay) throws InterruptedException {
    if (!delay.isZero()) {
      Thread.sleep(delay);
    }
  }
}
