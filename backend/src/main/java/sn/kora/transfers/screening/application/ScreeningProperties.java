package sn.kora.transfers.screening.application;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.Money;

/**
 * @param dailyLimits plafond journalier par niveau KYC, en XOF
 * @param newBeneficiaryGracePeriod délai de carence d'un nouveau bénéficiaire
 * @param freshBeneficiaryWindow fenêtre de la règle de fraude « bénéficiaire tout juste créé »
 * @param freshBeneficiaryAmountXof montant à partir duquel cette règle déclenche une revue
 * @param sanctionsMatchThreshold similarité de Jaro-Winkler à partir de laquelle un nom est une alerte
 * @param businessZone fuseau de la journée de référence des plafonds
 */
@ConfigurationProperties("kora.screening")
public record ScreeningProperties(
    Map<KycLevel, Long> dailyLimits,
    Duration newBeneficiaryGracePeriod,
    Duration freshBeneficiaryWindow,
    long freshBeneficiaryAmountXof,
    double sanctionsMatchThreshold,
    ZoneId businessZone) {

  public Money dailyLimitFor(KycLevel level) {
    return Money.xof(dailyLimits.get(level));
  }
}
