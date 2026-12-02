package sn.kora.transfers.approval;

/** API publique du module d'approbation. Les décisions restent internes : elles passent par les événements. */
public interface ApprovalApi {

  ApprovalIndicators indicators();
}
