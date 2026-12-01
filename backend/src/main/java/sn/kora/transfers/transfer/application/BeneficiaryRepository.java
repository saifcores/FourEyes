package sn.kora.transfers.transfer.application;

import java.util.List;
import java.util.Optional;

import sn.kora.transfers.shared.UserId;
import sn.kora.transfers.transfer.domain.Beneficiary;

public interface BeneficiaryRepository {

  Optional<Beneficiary> findById(String id);

  List<Beneficiary> findByOwner(UserId ownerId);

  void insert(Beneficiary beneficiary);
}
