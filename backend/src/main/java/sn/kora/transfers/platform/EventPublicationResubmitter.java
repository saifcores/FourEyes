package sn.kora.transfers.platform;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.modulith.events.IncompleteEventPublications;
import org.springframework.modulith.events.ResubmissionOptions;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Relance les publications d'événements restées incomplètes (écouteur en échec transitoire : base saturée,
 * verrou, redémarrage). Sans danger car tous les écouteurs sont idempotents (ADR-0006). L'âge minimal doit
 * dépasser la durée d'un envoi au rail, pour ne pas relancer un écouteur encore en cours.
 */
@Component
class EventPublicationResubmitter {

  private final IncompleteEventPublications publications;
  private final Duration minAge;

  EventPublicationResubmitter(
      IncompleteEventPublications publications, @Value("${kora.events.resubmit-after:2m}") Duration minAge) {
    this.publications = publications;
    this.minAge = minAge;
  }

  @Scheduled(
      initialDelayString = "${kora.events.resubmit-interval:1m}",
      fixedDelayString = "${kora.events.resubmit-interval:1m}")
  void resubmit() {
    publications.resubmitIncompletePublications(ResubmissionOptions.defaults().withMinAge(minAge));
  }
}
