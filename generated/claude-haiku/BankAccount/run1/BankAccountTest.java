package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2024-01-15T10:00:00Z"));
    }

    // ---------- helpers ----------

    /** A clock whose instant can be moved forward in tests. */
    static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceDays(long days) {
            instant = instant.plusSeconds(days * 86_400L);
        }

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private BankAccount account(long overdraft) {
        return new BankAccount("ACC-1", overdraft, clock);
    }

    private BankAccount accountWithBalance(long balance) {
        BankAccount acc = account(0);
        acc.deposit(balance);
        return acc;
    }

    // ---------- constructor ----------

    @Test
    void constructorInitializesDefaults() {
        BankAccount acc = account(500);
        assertEquals("ACC-1", acc.id());
        assertEquals(0, acc.balanceCents());
        assertEquals(500, acc.overdraftLimitCents());
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
        assertTrue(acc.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
    }

    @Test
    void defaultConstructorCreatesWorkingAccount() {
        BankAccount acc = new BankAccount("X", 0);
        acc.deposit(100);
        assertEquals(100, acc.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t"})
    void constructorRejectsBlankId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, clock));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("A", -1, clock));
    }

    @Test
    void constructorAcceptsZeroOverdraft() {
        assertDoesNotThrow(() -> new BankAccount("A", 0, clock));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount("A", 0, null));
    }

    // ---------- deposit ----------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        BankAccount acc = account(0);
        acc.deposit(2_500);
        assertEquals(2_500, acc.balanceCents());
        List<BankAccount.Transaction> h = acc.history();
        assertEquals(1, h.size());
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 2_500, 2_500), h.get(0));
    }

    @Test
    void depositAtMaximumIsAllowed() {
        BankAccount acc = account(0);
        acc.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, acc.balanceCents());
    }

    @Test
    void depositAboveMaximumIsRejected() {
        BankAccount acc = account(0);
        assertThrows(IllegalArgumentException.class, () -> acc.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, acc.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void depositRejectsNonPositiveAmounts(long cents) {
        BankAccount acc = account(0);
        assertThrows(IllegalArgumentException.class, () -> acc.deposit(cents));
        assertEquals(0, acc.balanceCents());
    }

    @Test
    void depositAllowedWhenFrozen() {
        BankAccount acc = account(0);
        acc.freeze();
        acc.deposit(300);
        assertEquals(300, acc.balanceCents());
    }

    @Test
    void depositRejectedWhenClosed() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, () -> acc.deposit(100));
    }

    // ---------- withdraw ----------

    @Test
    void withdrawReducesBalanceAndRecordsHistory() {
        BankAccount acc = accountWithBalance(5_000);
        acc.withdraw(1_200);
        assertEquals(3_800, acc.balanceCents());
        BankAccount.Transaction last = acc.history().get(acc.history().size() - 1);
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.WITHDRAWAL, 1_200, 3_800), last);
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5})
    void withdrawRejectsNonPositiveAmounts(long cents) {
        BankAccount acc = accountWithBalance(1_000);
        assertThrows(IllegalArgumentException.class, () -> acc.withdraw(cents));
        assertEquals(1_000, acc.balanceCents());
    }

    @Test
    void withdrawCanUseOverdraftExactlyToLimit() {
        BankAccount acc = new BankAccount("A", 300, clock);
        acc.deposit(100);
        acc.withdraw(400);
        assertEquals(-300, acc.balanceCents());
    }

    @Test
    void withdrawBeyondOverdraftThrowsInsufficientFundsWithShortfall() {
        BankAccount acc = new BankAccount("A", 300, clock);
        acc.deposit(100);
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class, () -> acc.withdraw(401));
        assertEquals(1, ex.shortfallCents());
        assertEquals(100, acc.balanceCents());
    }

    @Test
    void withdrawWithZeroOverdraftCannotGoNegative() {
        BankAccount acc = accountWithBalance(50);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> acc.withdraw(51));
        assertEquals(50, acc.balanceCents());
    }

    @Test
    void withdrawWhenFrozenIsRejected() {
        BankAccount acc = accountWithBalance(1_000);
        acc.freeze();
        assertThrows(IllegalStateException.class, () -> acc.withdraw(100));
        assertEquals(1_000, acc.balanceCents());
    }

    @Test
    void withdrawWhenClosedIsRejected() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
    }

    @Test
    void dailyLimitIsEnforcedAcrossWithdrawals() {
        BankAccount acc = accountWithBalance(100_000);
        acc.withdraw(30_000);
        acc.withdraw(20_000);
        assertEquals(0, acc.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
        assertEquals(50_000, 100_000 - acc.balanceCents());
    }

    @Test
    void withdrawalExactlyAtDailyLimitIsAllowed() {
        BankAccount acc = accountWithBalance(100_000);
        acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(50_000, acc.balanceCents());
    }

    @Test
    void dailyLimitResetsOnNextDay() {
        BankAccount acc = accountWithBalance(200_000);
        acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
        clock.advanceDays(1);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        acc.withdraw(10_000);
        assertEquals(200_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 10_000, acc.balanceCents());
    }

    @Test
    void depositsDoNotCountTowardDailyLimit() {
        BankAccount acc = account(0);
        acc.deposit(100_000);
        acc.deposit(100_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
    }

    @Test
    void rejectedWithdrawalDoesNotConsumeDailyLimit() {
        BankAccount acc = accountWithBalance(10_000);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> acc.withdraw(20_000));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
    }

    // ---------- transferTo ----------

    @Test
    void transferMovesMoneyAndRecordsBothSides() {
        BankAccount from = accountWithBalance(5_000);
        BankAccount to = new BankAccount("B", 0, clock);
        from.transferTo(to, 1_500);
        assertEquals(3_500, from.balanceCents());
        assertEquals(1_500, to.balanceCents());
        assertEquals(BankAccount.TransactionType.TRANSFER_OUT,
                from.history().get(from.history().size() - 1).type());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN,
                to.history().get(0).type());
    }

    @Test
    void transferCountsTowardSenderDailyLimit() {
        BankAccount from = accountWithBalance(200_000);
        BankAccount to = new BankAccount("B", 0, clock);
        from.transferTo(to, 40_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 40_000, from.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 10_001));
    }

    @Test
    void transferDoesNotCountTowardReceiverDailyLimit() {
        BankAccount from = accountWithBalance(200_000);
        BankAccount to = new BankAccount("B", 0, clock);
        from.transferTo(to, 50_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, to.remainingDailyLimitCents());
    }

    @Test
    void transferToSelfIsRejected() {
        BankAccount acc = accountWithBalance(1_000);
        assertThrows(IllegalArgumentException.class, () -> acc.transferTo(acc, 100));
        assertEquals(1_000, acc.balanceCents());
    }

    @Test
    void transferToNullIsRejected() {
        BankAccount acc = accountWithBalance(1_000);
        assertThrows(NullPointerException.class, () -> acc.transferTo(null, 100));
    }

    @Test
    void transferRejectsNonPositiveAmount() {
        BankAccount from = accountWithBalance(1_000);
        BankAccount to = new BankAccount("B", 0, clock);
        assertThrows(IllegalArgumentException.class, () -> from.transferTo(to, 0));
        assertEquals(1_000, from.balanceCents());
        assertEquals(0, to.balanceCents());
    }

    @Test
    void transferIsAtomicWhenReceiverIsClosed() {
        BankAccount from = accountWithBalance(1_000);
        BankAccount to = new BankAccount("B", 0, clock);
        to.close();
        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 500));
        assertEquals(1_000, from.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, from.remainingDailyLimitCents());
        assertEquals(1, from.history().size());
    }

    @Test
    void transferFromFrozenSenderIsRejected() {
        BankAccount from = accountWithBalance(1_000);
        from.freeze();
        BankAccount to = new BankAccount("B", 0, clock);
        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 100));
        assertEquals(0, to.balanceCents());
    }

    @Test
    void transferToFrozenReceiverIsAllowed() {
        BankAccount from = accountWithBalance(1_000);
        BankAccount to = new BankAccount("B", 0, clock);
        to.freeze();
        from.transferTo(to, 400);
        assertEquals(400, to.balanceCents());
    }

    @Test
    void transferInsufficientFundsLeavesBothUnchanged() {
        BankAccount from = accountWithBalance(100);
        BankAccount to = new BankAccount("B", 0, clock);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> from.transferTo(to, 101));
        assertEquals(100, from.balanceCents());
        assertEquals(0, to.balanceCents());
        assertTrue(to.history().isEmpty());
    }

    // ---------- monthly fee ----------

    @Test
    void monthlyFeeChargedWhenBelowMinimum() {
        BankAccount acc = accountWithBalance(BankAccount.MINIMUM_BALANCE_CENTS - 1);
        acc.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        BankAccount.Transaction last = acc.history().get(acc.history().size() - 1);
        assertEquals(BankAccount.TransactionType.FEE, last.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, last.amountCents());
    }

    @Test
    void monthlyFeeNotChargedAtExactlyMinimum() {
        BankAccount acc = accountWithBalance(BankAccount.MINIMUM_BALANCE_CENTS);
        acc.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, acc.balanceCents());
        assertEquals(1, acc.history().size());
    }

    @Test
    void monthlyFeeChargedEvenIfItDropsBalanceBelowOverdraftLimit() {
        BankAccount acc = new BankAccount("A", 0, clock);
        acc.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
    }

    @Test
    void monthlyFeeDoesNotConsumeDailyLimit() {
        BankAccount acc = account(0);
        acc.applyMonthlyFee();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
    }

    @Test
    void monthlyFeeAppliedWhenFrozen() {
        BankAccount acc = account(0);
        acc.freeze();
        acc.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
    }

    @Test
    void monthlyFeeIgnoredWhenClosed() {
        BankAccount acc = account(0);
        acc.close();
        acc.applyMonthlyFee();
        assertEquals(0, acc.balanceCents());
        assertTrue(acc.history().isEmpty());
    }

    // ---------- status transitions ----------

    @Test
    void freezeAndUnfreezeRoundTrip() {
        BankAccount acc = account(0);
        acc.freeze();
        assertEquals(BankAccount.Status.FROZEN, acc.status());
        acc.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
    }

    @Test
    void freezingFrozenAccountThrows() {
        BankAccount acc = account(0);
        acc.freeze();
        assertThrows(IllegalStateException.class, acc::freeze);
    }

    @Test
    void freezingClosedAccountThrows() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::freeze);
    }

    @Test
    void unfreezingActiveAccountThrows() {
        BankAccount acc = account(0);
        assertThrows(IllegalStateException.class, acc::unfreeze);
    }

    @Test
    void unfreezingClosedAccountThrows() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::unfreeze);
    }

    @Test
    void closeRequiresZeroBalance() {
        BankAccount acc = accountWithBalance(1);
        assertThrows(IllegalStateException.class, acc::close);
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
    }

    @Test
    void closeWithZeroBalanceSucceedsFromActive() {
        BankAccount acc = account(0);
        acc.close();
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    @Test
    void closeWithZeroBalanceSucceedsFromFrozen() {
        BankAccount acc = account(0);
        acc.freeze();
        acc.close();
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    @Test
    void closeNegativeBalanceIsRejected() {
        BankAccount acc = new BankAccount("A", 500, clock);
        acc.withdraw(200);
        assertThrows(IllegalStateException.class, acc::close);
    }

    @Test
    void closedAccountCannotBeClosedAgain() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::close);
    }

    @Test
    void closedAccountCannotBeUnfrozenOrFrozen() {
        BankAccount acc = account(0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::freeze);
        assertThrows(IllegalStateException.class, acc::unfreeze);
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    // ---------- history ----------

    @Test
    void historyIsUnmodifiable() {
        BankAccount acc = accountWithBalance(100);
        List<BankAccount.Transaction> h = acc.history();
        assertThrows(UnsupportedOperationException.class,
                () -> h.add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1, 1)));
    }

    @Test
    void historyRecordsChronologicalOrderAndRunningBalances() {
        BankAccount acc = account(1_000);
        acc.deposit(5_000);
        acc.withdraw(2_000);
        acc.deposit(300);
        List<BankAccount.Transaction> h = acc.history();
        assertEquals(3, h.size());
        assertEquals(5_000, h.get(0).balanceAfterCents());
        assertEquals(3_000, h.get(1).balanceAfterCents());
        assertEquals(3_300, h.get(2).balanceAfterCents());
    }

    @Test
    void rejectedOperationsDoNotAppearInHistory() {
        BankAccount acc = accountWithBalance(100);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> acc.withdraw(1_000));
        assertThrows(IllegalArgumentException.class, () -> acc.deposit(-1));
        assertEquals(1, acc.history().size());
    }

    // ---------- remaining daily limit ----------

    @Test
    void remainingDailyLimitDecreasesWithWithdrawals() {
        BankAccount acc = accountWithBalance(100_000);
        acc.withdraw(12_345);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 12_345, acc.remainingDailyLimitCents());
    }
}
