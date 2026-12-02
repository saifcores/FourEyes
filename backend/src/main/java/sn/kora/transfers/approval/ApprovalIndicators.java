package sn.kora.transfers.approval;

/**
 * Compteurs lus dans le seul schéma {@code approval}. {@code selfApprovals} interroge la table des décisions :
 * la contrainte {@code approver_id <> maker_id} y rend une auto-approbation impossible.
 */
public record ApprovalIndicators(long pendingRequests, long selfApprovals, long refusedSelfApprovals) {
}
