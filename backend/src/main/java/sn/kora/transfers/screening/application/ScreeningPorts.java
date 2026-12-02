package sn.kora.transfers.screening.application;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import sn.kora.transfers.screening.domain.AccountProfile;
import sn.kora.transfers.screening.domain.CaseStatus;
import sn.kora.transfers.screening.domain.ScreeningCase;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

public final class ScreeningPorts {

  private ScreeningPorts() {
  }

  public interface AccountProfiles {

    Optional<AccountProfile> find(AccountNumber account);

    List<AccountProfile> findByOwner(UserId owner, int limit);

    void upsert(AccountProfile profile);
  }

  public interface SanctionsList {

    List<String> names();
  }

  /** Consommation des plafonds journaliers (ADR-0007). */
  public interface DailyUsage {

    /** Ajoute le montant si le total reste sous le plafond ; renvoie {@code false} sinon, sans rien modifier. */
    boolean tryConsume(AccountNumber account, LocalDate businessDate, Money amount, Money limit);

    void restore(AccountNumber account, LocalDate businessDate, Money amount);

    Money consumed(AccountNumber account, LocalDate businessDate);
  }

  public interface ScreeningCases {

    Optional<ScreeningCase> find(TransferId transferId);

    Optional<ScreeningCase> lock(TransferId transferId);

    List<ScreeningCase> findByStatus(CaseStatus status, int limit);

    long countByStatus(CaseStatus status);

    void insert(ScreeningCase screeningCase);

    void update(ScreeningCase screeningCase);
  }
}
