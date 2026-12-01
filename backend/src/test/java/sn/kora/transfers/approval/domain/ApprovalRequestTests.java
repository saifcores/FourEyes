package sn.kora.transfers.approval.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import sn.kora.transfers.events.ApprovalDecided;
import sn.kora.transfers.events.ApprovalLevel;
import sn.kora.transfers.events.ApprovalOutcome;
import sn.kora.transfers.events.ApprovalRequired;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;
import sn.kora.transfers.shared.UserId;

class ApprovalRequestTests {

  private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
  private static final UserId MAKER = UserId.of("aissatou");
  private static final UserId MOUSSA = UserId.of("moussa");
  private static final UserId FATOU = UserId.of("fatou");
  private static final Set<CheckerRole> N1 = Set.of(CheckerRole.CHECKER_N1);
  private static final Set<CheckerRole> N1_N2 = Set.of(CheckerRole.CHECKER_N1, CheckerRole.CHECKER_N2);

  private final ApprovalPolicy policy = new ApprovalPolicy(Money.xof(500_000), Money.xof(5_000_000));

  @ParameterizedTest
  @CsvSource({
      "150000, false, AUTO",
      "499999, false, AUTO",
      "150000, true, N1",
      "500000, false, N1",
      "4999999, true, N1",
      "5000000, false, N2",
      "12000000, true, N2"})
  void matrixPicksTheMostDemandingLevel(long amountXof, boolean newBeneficiary, ApprovalLevel expected) {
    assertThat(policy.requiredLevel(Money.xof(amountXof), newBeneficiary)).isEqualTo(expected);
  }

  @Test
  void automaticRequestIsApprovedAtOnce() {
    var request = open(ApprovalLevel.AUTO);

    assertThat(request.status()).isEqualTo(RequestStatus.APPROVED);
    assertThat(request.pullEvents()).singleElement().isInstanceOfSatisfying(ApprovalDecided.class,
        decided -> assertThat(decided.automatic()).isTrue());
  }

  @Test
  void makerCannotApproveTheirOwnTransfer() {
    var request = open(ApprovalLevel.N1);

    assertThatThrownBy(() -> request.approve(MAKER, N1_N2, null, NOW))
        .isInstanceOfSatisfying(ApprovalRefusedException.class,
            refused -> assertThat(refused.code()).isEqualTo("SELF_APPROVAL"));
    assertThat(request.status()).isEqualTo(RequestStatus.PENDING);
  }

  @Test
  void doubleApprovalNeedsTwoDistinctCheckers() {
    var request = open(ApprovalLevel.N2);

    request.approve(FATOU, N1_N2, null, NOW);
    assertThat(request.status()).isEqualTo(RequestStatus.PENDING);
    assertThat(request.nextLevel()).isEqualTo(ApprovalLevel.N2);

    assertThatThrownBy(() -> request.approve(FATOU, N1_N2, null, NOW))
        .isInstanceOfSatisfying(ApprovalRefusedException.class,
            refused -> assertThat(refused.code()).isEqualTo("ALREADY_DECIDED"));
    assertThatThrownBy(() -> request.approve(MOUSSA, N1, null, NOW))
        .isInstanceOfSatisfying(ApprovalRefusedException.class,
            refused -> assertThat(refused.code()).isEqualTo("MISSING_ROLE"));
  }

  @Test
  void levelOneThenLevelTwoApproves() {
    var request = open(ApprovalLevel.N2);

    request.approve(MOUSSA, N1, "OK N1", NOW);
    request.approve(FATOU, N1_N2, "OK N2", NOW);

    assertThat(request.status()).isEqualTo(RequestStatus.APPROVED);
    assertThat(request.pullEvents()).singleElement().isInstanceOfSatisfying(ApprovalDecided.class,
        decided -> assertThat(decided.decidedBy()).isEqualTo(FATOU));
  }

  @Test
  void overdueRequestExpiresOnceAndCannotBeDecidedAnymore() {
    var request = open(ApprovalLevel.N1);

    assertThat(request.expireIfOverdue(NOW.plus(Duration.ofHours(47)))).isFalse();
    assertThat(request.expireIfOverdue(NOW.plus(Duration.ofHours(48)))).isTrue();
    assertThat(request.expireIfOverdue(NOW.plus(Duration.ofHours(49)))).isFalse();

    assertThat(request.pullEvents()).singleElement().isInstanceOfSatisfying(ApprovalDecided.class,
        decided -> assertThat(decided.outcome()).isEqualTo(ApprovalOutcome.EXPIRED));
    assertThatThrownBy(() -> request.approve(MOUSSA, N1, null, NOW))
        .isInstanceOfSatisfying(ApprovalRefusedException.class,
            refused -> assertThat(refused.code()).isEqualTo("NOT_PENDING"));
  }

  private static ApprovalRequest open(ApprovalLevel level) {
    var request = ApprovalRequest.open(
        TransferId.newId(), MAKER, Money.xof(2_000_000), level, NOW, NOW.plus(Duration.ofHours(48)));
    if (level != ApprovalLevel.AUTO) {
      assertThat(request.pullEvents()).singleElement().isInstanceOf(ApprovalRequired.class);
    }
    return request;
  }
}
