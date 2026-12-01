package sn.kora.transfers.screening.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import sn.kora.transfers.screening.KycLevel;
import sn.kora.transfers.screening.domain.AccountProfile;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.UserId;

@Entity
@Table(schema = "screening", name = "account_profile")
class AccountProfileEntity {

  @Id
  @Column(name = "account_number")
  private String accountNumber;

  @Column(name = "owner_id", nullable = false)
  private String ownerId;

  @Enumerated(EnumType.STRING)
  @Column(name = "kyc_level", nullable = false)
  private KycLevel kycLevel;

  protected AccountProfileEntity() {
  }

  AccountProfileEntity(AccountProfile profile) {
    accountNumber = profile.account().value();
    copyStateFrom(profile);
  }

  void copyStateFrom(AccountProfile profile) {
    ownerId = profile.ownerId().value();
    kycLevel = profile.kycLevel();
  }

  AccountProfile toDomain() {
    return new AccountProfile(AccountNumber.of(accountNumber), UserId.of(ownerId), kycLevel);
  }
}
