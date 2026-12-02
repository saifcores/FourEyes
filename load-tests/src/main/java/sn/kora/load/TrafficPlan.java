package sn.kora.load;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;

/**
 * Génère le mélange de virements. Les catégories sont tirées selon des poids fixes ; la graine rend le tirage
 * reproductible.
 */
final class TrafficPlan {

  enum Category {
    ROUTINE(77),
    LEVEL_ONE(13),
    LEVEL_TWO(2),
    KYC_ONE_LIMIT(5),
    INSUFFICIENT_FUNDS(1),
    SANCTIONS(1),
    FRESH_BENEFICIARY(1);

    final int weight;

    Category(int weight) {
      this.weight = weight;
    }
  }

  /**
   * @param freshBeneficiaryName non nul si le maker doit d'abord enregistrer un nouveau bénéficiaire
   * @param duplicates nombre d'envois supplémentaires avec la même clé d'idempotence
   */
  record Planned(
      int index,
      Category category,
      String maker,
      String account,
      Population.Beneficiary beneficiary,
      String freshBeneficiaryName,
      long amountXof,
      String key,
      int duplicates) {
  }

  private static final double DUPLICATE_RATE = 0.05;

  private TrafficPlan() {
  }

  static List<Planned> generate(Population population, int count, long seed, String runId) {
    var random = RandomGeneratorFactory.<RandomGenerator>of("L64X128MixRandom").create(seed);
    var totalWeight = 0;
    for (var category : Category.values()) {
      totalWeight += category.weight;
    }
    var plans = new ArrayList<Planned>(count);
    for (var i = 0; i < count; i++) {
      var category = draw(random, totalWeight);
      var maker = population.makers().get(random.nextInt(population.makers().size()));
      var known = maker.knownBeneficiaries().get(random.nextInt(maker.knownBeneficiaries().size()));
      var key = "%s-%05d".formatted(runId, i);
      var duplicates = random.nextDouble() < DUPLICATE_RATE ? 1 + random.nextInt(2) : 0;
      plans.add(switch (category) {
        case ROUTINE -> plan(i, category, maker, pick(random, maker.richAccounts()), known, null,
            logUniform(random, 5_000, 499_999), key, duplicates);
        case LEVEL_ONE -> plan(i, category, maker, pick(random, maker.richAccounts()), known, null,
            logUniform(random, 500_000, 4_999_999), key, duplicates);
        case LEVEL_TWO -> plan(i, category, maker, pick(random, maker.richAccounts()), known, null,
            logUniform(random, 5_000_000, 15_000_000), key, duplicates);
        case KYC_ONE_LIMIT -> plan(i, category, maker, pick(random, maker.kycOneAccounts()), known, null,
            logUniform(random, 200_000, 450_000), key, duplicates);
        case INSUFFICIENT_FUNDS -> plan(i, category, maker, pick(random, maker.poorAccounts()), known, null,
            logUniform(random, 250_000, 450_000), key, duplicates);
        case SANCTIONS -> plan(i, category, maker, pick(random, maker.richAccounts()),
            pick(random, maker.sanctionedLookalikes()), null, logUniform(random, 50_000, 300_000), key, duplicates);
        case FRESH_BENEFICIARY -> plan(i, category, maker, pick(random, maker.richAccounts()), null,
            "Nouveau Bénéficiaire " + i, logUniform(random, 600_000, 1_000_000), key, duplicates);
      });
    }
    return plans;
  }

  private static Planned plan(
      int index, Category category, Population.Maker maker, String account, Population.Beneficiary beneficiary,
      String freshName, long amount, String key, int duplicates) {
    return new Planned(index, category, maker.username(), account, beneficiary, freshName, amount, key, duplicates);
  }

  private static Category draw(RandomGenerator random, int totalWeight) {
    var ticket = random.nextInt(totalWeight);
    for (var category : Category.values()) {
      ticket -= category.weight;
      if (ticket < 0) {
        return category;
      }
    }
    throw new IllegalStateException();
  }

  private static <T> T pick(RandomGenerator random, List<T> values) {
    return values.get(random.nextInt(values.size()));
  }

  private static long logUniform(RandomGenerator random, long min, long max) {
    var value = Math.exp(Math.log(min) + random.nextDouble() * (Math.log(max) - Math.log(min)));
    return Math.max(min, Math.min(max, Math.round(value / 100.0) * 100));
  }
}
