package sn.kora.rail;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Comportement aléatoire du rail, en plus des déclencheurs déterministes portés par la destination.
 *
 * @param latency délai de traitement normal d'un ordre
 * @param slowDelay délai d'un ordre lent ou perdu, supérieur au timeout de la banque (30 s)
 * @param rejectRate part des ordres rejetés
 * @param slowRate part des ordres réglés mais dont la réponse arrive après le timeout
 * @param lossRate part des ordres perdus avant enregistrement
 * @param seed graine du tirage aléatoire, pour rejouer une campagne à l'identique
 */
@ConfigurationProperties("rail")
public record RailProperties(
    Duration latency,
    Duration slowDelay,
    double rejectRate,
    double slowRate,
    double lossRate,
    Long seed) {
}
