package sn.kora.transfers.shared;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class MoneyTests {

  @Test
  void addsAndSubtractsWholeFrancs() {
    var balance = Money.xof(1_000_000);

    var result = balance.minus(Money.xof(400_000)).plus(Money.xof(150_000));

    assertThat(result).isEqualTo(Money.xof(750_000));
  }

  @Test
  void refusesNonPositiveOperationAmounts() {
    assertThatThrownBy(() -> Money.ZERO.requirePositive()).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Money.xof(-1).requirePositive()).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void detectsOverflowInsteadOfWrappingAround() {
    var huge = Money.xof(Long.MAX_VALUE);

    assertThatThrownBy(() -> huge.plus(Money.xof(1))).isInstanceOf(ArithmeticException.class);
  }

  @Test
  void validatesAccountNumberFormat() {
    assertThat(AccountNumber.of("SN-KORA-000123").value()).isEqualTo("SN-KORA-000123");
    assertThatThrownBy(() -> AccountNumber.of("000123")).isInstanceOf(IllegalArgumentException.class);
  }
}
