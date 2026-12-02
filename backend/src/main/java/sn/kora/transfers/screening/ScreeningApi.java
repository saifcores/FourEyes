package sn.kora.transfers.screening;

import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.UserId;

public interface ScreeningApi {

  /** Rattache un compte à son titulaire et à son niveau KYC (données de simulation). */
  void registerAccountProfile(AccountNumber account, UserId ownerId, KycLevel kycLevel);

  /** Dossiers encore en revue conformité. */
  long casesInReview();
}
