package sn.kora.transfers.screening.application;

import sn.kora.transfers.ledger.AccountSnapshot;
import sn.kora.transfers.screening.domain.AccountProfile;
import sn.kora.transfers.shared.Money;

public record AccountOverview(AccountProfile profile, AccountSnapshot account, Money dailyLimit, Money consumedToday) {
}
