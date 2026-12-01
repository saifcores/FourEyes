package sn.kora.transfers.ledger.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.TransferId;

/** Écriture en partie double, immuable une fois créée. */
public final class JournalEntry {

  private final UUID id;
  private final JournalType type;
  private final TransferId transferId;
  private final Instant postedAt;
  private final List<Posting> postings;

  private JournalEntry(UUID id, JournalType type, TransferId transferId, Instant postedAt, List<Posting> postings) {
    this.id = Objects.requireNonNull(id);
    this.type = Objects.requireNonNull(type);
    this.postedAt = Objects.requireNonNull(postedAt);
    this.postings = List.copyOf(postings);
    if ((type == JournalType.OPENING) != (transferId == null)) {
      throw new LedgerRuleViolation("Seul un journal d'ouverture est sans virement : " + type);
    }
    this.transferId = transferId;
    requireBalanced();
  }

  public static JournalEntry post(JournalType type, TransferId transferId, List<Posting> postings, Instant at) {
    return new JournalEntry(UUID.randomUUID(), type, transferId, at, postings);
  }

  /** Mouvement simple : débit d'un compte, crédit d'un autre, du même montant. */
  public static JournalEntry move(
      JournalType type, TransferId transferId, UUID debitAccountId, UUID creditAccountId, Money amount, Instant at) {
    amount.requirePositive();
    return post(type, transferId, List.of(Posting.debit(debitAccountId, amount), Posting.credit(creditAccountId, amount)), at);
  }

  private void requireBalanced() {
    if (postings.size() < 2) {
      throw new LedgerRuleViolation("Un journal compte au moins deux lignes");
    }
    var totalDebit = postings.stream().map(Posting::debit).reduce(Money.ZERO, Money::plus);
    var totalCredit = postings.stream().map(Posting::credit).reduce(Money.ZERO, Money::plus);
    if (!totalDebit.equals(totalCredit)) {
      throw new LedgerRuleViolation("Journal déséquilibré : débits %s, crédits %s".formatted(totalDebit, totalCredit));
    }
  }

  public UUID id() {
    return id;
  }

  public JournalType type() {
    return type;
  }

  public Optional<TransferId> transferId() {
    return Optional.ofNullable(transferId);
  }

  public Instant postedAt() {
    return postedAt;
  }

  public List<Posting> postings() {
    return postings;
  }
}
