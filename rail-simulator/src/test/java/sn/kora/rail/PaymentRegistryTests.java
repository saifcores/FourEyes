package sn.kora.rail;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.UUID;
import java.util.random.RandomGeneratorFactory;

import org.junit.jupiter.api.Test;

import sn.kora.rail.PaymentRegistry.Behavior;
import sn.kora.rail.PaymentRegistry.PaymentRequest;
import sn.kora.rail.PaymentRegistry.Status;

class PaymentRegistryTests {

  private final PaymentRegistry registry = new PaymentRegistry(
      new RailProperties(Duration.ZERO, Duration.ZERO, 0, 0, 0, null),
      RandomGeneratorFactory.of("L64X128MixRandom").create(42));

  @Test
  void resentOrderGetsTheFirstAnswerAndIsNotSettledTwice() {
    var request = request("SN-BICI-004211");

    var first = registry.receive(request);
    var second = registry.receive(request);

    assertThat(first.duplicate()).isFalse();
    assertThat(second.duplicate()).isTrue();
    assertThat(second.payment()).isEqualTo(first.payment());
    assertThat(registry.stats().received()).isEqualTo(1);
    assertThat(registry.stats().duplicates()).isEqualTo(1);
    assertThat(registry.stats().settledAmountXof()).isEqualTo(150_000);
  }

  @Test
  void destinationTriggersAreDeterministic() {
    assertThat(registry.receive(request("SN-CLOSED-1")).payment().status()).isEqualTo(Status.REJECTED);

    var slow = registry.receive(request("SN-SLOW-1"));
    assertThat(slow.behavior()).isEqualTo(Behavior.SLOW);
    assertThat(registry.find(slow.payment().orderId())).hasValueSatisfying(
        payment -> assertThat(payment.status()).isEqualTo(Status.SETTLED));

    var lost = request("SN-LOST-1");
    assertThat(registry.receive(lost).payment()).isNull();
    assertThat(registry.find(lost.orderId())).isEmpty();
  }

  @Test
  void randomRatesAreApplied() {
    var lossy = new PaymentRegistry(
        new RailProperties(Duration.ZERO, Duration.ZERO, 0.2, 0, 0, null),
        RandomGeneratorFactory.of("L64X128MixRandom").create(7));

    for (var i = 0; i < 10_000; i++) {
      lossy.receive(request("SN-BICI-" + i));
    }

    var rejected = lossy.stats().byStatus().get(Status.REJECTED);
    assertThat(rejected).isBetween(1_800L, 2_200L);
  }

  private static PaymentRequest request(String destination) {
    return new PaymentRequest(
        UUID.randomUUID(), UUID.randomUUID(), "SN-KORA-000123", "Moustapha Fall", destination, 150_000, "INTERBANK");
  }
}
