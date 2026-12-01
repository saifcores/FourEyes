package sn.kora.transfers.ledger.application;

import java.util.UUID;

import sn.kora.transfers.events.ReservationRefusal;

public sealed interface ReservationResult {

  record Reserved(UUID holdId) implements ReservationResult {
  }

  record Refused(ReservationRefusal reason) implements ReservationResult {
  }
}
