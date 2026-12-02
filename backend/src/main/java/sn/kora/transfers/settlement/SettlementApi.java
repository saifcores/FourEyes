package sn.kora.transfers.settlement;

/** API publique du règlement. L'envoi au rail et la réconciliation restent internes. */
public interface SettlementApi {

  /** Lecture seule : ordres {@code UNKNOWN} et écart transit / ordres ouverts, sans interroger le rail. */
  SettlementSnapshot snapshot();
}
