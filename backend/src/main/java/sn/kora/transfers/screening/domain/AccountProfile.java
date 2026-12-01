package sn.kora.transfers.screening.domain;

import java.util.Objects;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.UserId;

public record AccountProfile(AccountNumber account, UserId ownerId, KycLevel kycLevel) {

  public AccountProfile {
    Objects.requireNonNull(account);
    Objects.requireNonNull(ownerId);
    Objects.requireNonNull(kycLevel);
  }
}
