package sn.kora.transfers.settlement.application;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param railBaseUrl adresse du rail de paiement (simulateur)
 * @param railTimeout délai au-delà duquel le résultat d'un envoi est inconnu
 * @param reconciliationGracePeriod âge minimal d'un ordre avant que la réconciliation l'interroge : un ordre
 *     encore en vol au rail ne doit pas être déclaré « jamais reçu »
 */
@ConfigurationProperties("kora.settlement")
public record SettlementProperties(URI railBaseUrl, Duration railTimeout, Duration reconciliationGracePeriod) {
}
