package sn.kora.transfers.approval.application;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

import sn.kora.transfers.approval.domain.ApprovalPolicy;
import sn.kora.transfers.shared.Money;

/**
 * @param autoThresholdXof S1 — seuil de traitement automatique
 * @param doubleApprovalThresholdXof S2 — seuil de double validation
 * @param expiration délai au-delà duquel une demande sans décision finale expire
 */
@ConfigurationProperties("kora.approval")
public record ApprovalProperties(long autoThresholdXof, long doubleApprovalThresholdXof, Duration expiration) {

  public ApprovalPolicy policy() {
    return new ApprovalPolicy(Money.xof(autoThresholdXof), Money.xof(doubleApprovalThresholdXof));
  }
}
