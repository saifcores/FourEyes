package sn.kora.transfers.ledger.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sn.kora.transfers.events.FundsReservationFailed;
import sn.kora.transfers.events.FundsReserved;
import sn.kora.transfers.events.ReservationRefusal;
import sn.kora.transfers.ledger.AccountSnapshot;
import sn.kora.transfers.ledger.AccountStatus;
import sn.kora.transfers.ledger.LedgerApi;
import sn.kora.transfers.ledger.domain.Account;
import sn.kora.transfers.ledger.domain.Hold;
import sn.kora.transfers.ledger.domain.HoldStatus;
import sn.kora.transfers.ledger.domain.InternalAccounts;
import sn.kora.transfers.ledger.domain.JournalEntry;
import sn.kora.transfers.ledger.domain.JournalType;
import sn.kora.transfers.ledger.domain.LedgerRuleViolation;
import sn.kora.transfers.shared.AccountNumber;
import sn.kora.transfers.shared.Money;
import sn.kora.transfers.shared.PaymentChannel;
import sn.kora.transfers.shared.TransferId;

/**
 * Cas d'usage du ledger. Chaque opération sur un virement est idempotente : la rejouer après succès
 * ne produit ni second hold ni seconde écriture (voir ADR-0006).
 */
@Service
@Transactional
public class LedgerService implements LedgerApi {

  private final AccountRepository accounts;
  private final HoldRepository holds;
  private final JournalRepository journals;
  private final ApplicationEventPublisher events;
  private final Clock clock;

  public LedgerService(
      AccountRepository accounts, HoldRepository holds, JournalRepository journals,
      ApplicationEventPublisher events, Clock clock) {
    this.accounts = accounts;
    this.holds = holds;
    this.journals = journals;
    this.events = events;
    this.clock = clock;
  }

  @Override
  @Transactional(readOnly = true)
  public Optional<AccountSnapshot> findAccount(AccountNumber number) {
    return accounts.findByNumber(number).map(this::snapshotOf);
  }

  @Override
  public AccountSnapshot openCustomerAccount(AccountNumber number, Money openingBalance) {
    if (openingBalance.signum() < 0) {
      throw new IllegalArgumentException("Solde d'ouverture négatif : " + openingBalance);
    }
    if (accounts.findByNumber(number).isPresent()) {
      throw new LedgerRuleViolation("Le compte %s existe déjà".formatted(number));
    }
    var now = now();
    var account = Account.openCustomer(number, now);
    accounts.insert(account);
    if (openingBalance.signum() > 0) {
      var equity = internal(InternalAccounts.EQUITY);
      journals.append(JournalEntry.move(JournalType.OPENING, null, equity.id(), account.id(), openingBalance, now));
    }
    return snapshotOf(account);
  }

  public void changeStatus(AccountNumber number, AccountStatus status) {
    var account = accounts.lockByNumber(number)
        .orElseThrow(() -> new LedgerRuleViolation("Compte inconnu : " + number));
    switch (status) {
      case ACTIVE -> account.unblock();
      case BLOCKED -> account.block();
    }
    accounts.update(account);
  }

  /**
   * Pose le hold d'un virement sous verrou du compte, puis publie {@link FundsReserved} ou
   * {@link FundsReservationFailed} dans la même transaction (outbox).
   */
  public ReservationResult reserve(TransferId transferId, AccountNumber number, Money amount) {
    amount.requirePositive();
    var account = accounts.lockByNumber(number);
    if (account.isEmpty()) {
      return refuse(transferId, number, amount, ReservationRefusal.ACCOUNT_NOT_FOUND);
    }
    var existing = holds.findByTransferId(transferId);
    if (existing.isPresent()) {
      return new ReservationResult.Reserved(existing.get().id());
    }
    var refusal = account.get().refusalFor(amount, available(account.get()));
    if (refusal.isPresent()) {
      return refuse(transferId, number, amount, refusal.get());
    }
    var now = now();
    var hold = Hold.place(transferId, account.get().id(), amount, now);
    holds.insert(hold);
    events.publishEvent(new FundsReserved(transferId, number, amount, now));
    return new ReservationResult.Reserved(hold.id());
  }

  /** Libère le hold d'un virement rejeté ou annulé. Sans effet si le hold n'existe pas ou est déjà libéré. */
  public void release(TransferId transferId) {
    var hold = holds.lockByTransferId(transferId);
    if (hold.isEmpty() || hold.get().status() == HoldStatus.RELEASED) {
      return;
    }
    hold.get().release(now());
    holds.update(hold.get());
  }

  /** Débite le client au profit du compte de transit au moment de l'envoi au rail. */
  public void capture(TransferId transferId) {
    var hold = requireHold(transferId);
    if (hold.status() == HoldStatus.CAPTURED) {
      return;
    }
    var now = now();
    hold.capture(now);
    holds.update(hold);
    var transit = internal(InternalAccounts.TRANSIT);
    journals.append(JournalEntry.move(JournalType.CAPTURE, transferId, hold.accountId(), transit.id(), hold.amount(), now));
  }

  /** Solde le compte de transit vers le compte de compensation du canal. */
  public void settle(TransferId transferId, PaymentChannel channel) {
    if (journals.exists(transferId, JournalType.SETTLEMENT)) {
      return;
    }
    if (journals.exists(transferId, JournalType.REVERSAL)) {
      throw new LedgerRuleViolation("Virement %s déjà extourné : règlement impossible".formatted(transferId));
    }
    capture(transferId);
    var hold = requireHold(transferId);
    var transit = internal(InternalAccounts.TRANSIT);
    var clearing = internal(InternalAccounts.clearingFor(channel));
    journals.append(JournalEntry.move(
        JournalType.SETTLEMENT, transferId, transit.id(), clearing.id(), hold.amount(), now()));
  }

  /**
   * Restitue au client les fonds d'un virement rejeté par le rail. L'ordre a été envoyé, donc le hold
   * est capturé d'abord s'il ne l'est pas encore : les événements du rail peuvent précéder l'envoi.
   */
  public void reverse(TransferId transferId) {
    if (journals.exists(transferId, JournalType.REVERSAL)) {
      return;
    }
    if (journals.exists(transferId, JournalType.SETTLEMENT)) {
      throw new LedgerRuleViolation("Virement %s déjà réglé : extourne impossible".formatted(transferId));
    }
    capture(transferId);
    var hold = requireHold(transferId);
    var transit = internal(InternalAccounts.TRANSIT);
    journals.append(JournalEntry.move(
        JournalType.REVERSAL, transferId, transit.id(), hold.accountId(), hold.amount(), now()));
  }

  @Override
  @Transactional(readOnly = true)
  public Money transitBalance() {
    return accounts.bookBalance(internal(InternalAccounts.TRANSIT).id());
  }

  private ReservationResult refuse(TransferId transferId, AccountNumber number, Money amount, ReservationRefusal reason) {
    events.publishEvent(new FundsReservationFailed(transferId, number, amount, reason, now()));
    return new ReservationResult.Refused(reason);
  }

  private Hold requireHold(TransferId transferId) {
    return holds.lockByTransferId(transferId)
        .orElseThrow(() -> new LedgerRuleViolation("Aucun hold pour le virement " + transferId));
  }

  private Account internal(AccountNumber number) {
    return accounts.findByNumber(number)
        .orElseThrow(() -> new IllegalStateException("Compte interne manquant : " + number));
  }

  private Money available(Account account) {
    return accounts.bookBalance(account.id()).minus(holds.activeTotal(account.id()));
  }

  private AccountSnapshot snapshotOf(Account account) {
    var book = accounts.bookBalance(account.id());
    var held = holds.activeTotal(account.id());
    return new AccountSnapshot(account.number(), account.status(), book, held, book.minus(held));
  }

  private Instant now() {
    return Instant.now(clock);
  }
}
