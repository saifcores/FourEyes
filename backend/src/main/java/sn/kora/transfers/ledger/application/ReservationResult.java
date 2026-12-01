package sn.kora.transfers.ledger.application;

import java.util.UUID;

import sn.kora.transfers.ledger.ReservationRefusal;

public sealed interface ReservationResult {

  record Reserved(UUID holdId) implements ReservationResult {
  }

  record Refused(ReservationRefusal reason) implements ReservationResult {
  }
}
