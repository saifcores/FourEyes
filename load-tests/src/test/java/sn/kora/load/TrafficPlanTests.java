package sn.kora.load;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

class TrafficPlanTests {

  private final Population population = new Population(List.of(new Population.Maker(
      "aissatou", List.of("SN-KORA-100000"), List.of("SN-KORA-100001"), List.of("SN-KORA-100002"),
      List.of(new Population.Beneficiary("BEN-1", "Moustapha Fall", "INTERBANK")),
      List.of(new Population.Beneficiary("BEN-2", "Karim Noirvale", "INTERBANK")))));

  @Test
  void sameSeedGivesTheSameTraffic() {
    assertThat(TrafficPlan.generate(population, 500, 42, "run"))
        .isEqualTo(TrafficPlan.generate(population, 500, 42, "run"));
  }

  @Test
  void humanReviewShareLeavesRoomForTheAutomaticTarget() {
    var plans = TrafficPlan.generate(population, 10_000, 42, "run");
    var byCategory = plans.stream().collect(Collectors.groupingBy(TrafficPlan.Planned::category, Collectors.counting()));

    var human = byCategory.getOrDefault(TrafficPlan.Category.LEVEL_ONE, 0L)
        + byCategory.getOrDefault(TrafficPlan.Category.LEVEL_TWO, 0L)
        + byCategory.getOrDefault(TrafficPlan.Category.SANCTIONS, 0L)
        + byCategory.getOrDefault(TrafficPlan.Category.FRESH_BENEFICIARY, 0L);
    assertThat(human / 10_000.0).isBetween(0.15, 0.19);
    assertThat(plans).allSatisfy(plan -> assertThat(plan.amountXof()).isPositive());
    assertThat(plans.stream().map(TrafficPlan.Planned::key).distinct()).hasSize(10_000);
  }

  @Test
  void amountsMatchTheirCategory() {
    var plans = TrafficPlan.generate(population, 5_000, 7, "run");

    assertThat(plans).filteredOn(plan -> plan.category() == TrafficPlan.Category.ROUTINE)
        .allSatisfy(plan -> assertThat(plan.amountXof()).isLessThan(500_000));
    assertThat(plans).filteredOn(plan -> plan.category() == TrafficPlan.Category.LEVEL_TWO)
        .allSatisfy(plan -> assertThat(plan.amountXof()).isGreaterThanOrEqualTo(5_000_000));
  }
}
