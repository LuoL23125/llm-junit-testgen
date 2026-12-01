package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;

    /** Fixed clock so day-rollover behavior is deterministic. */
    private static Clock fixedClock() {
        return Clock.fixed(Instant.parse("2024-01-15T12:00:00Z"), ZONE);
    }

    /** Mutable clock allowing date changes. */
    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void setInstant(Instant newInstant) {
            this.instant = newInstant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private BankAccount account;

    @BeforeEach
    void setUp() {
        account = new BankAccount("acct-1", 0L, fixedClock());
    }

    // ---------- constructor ----------

    @Test
    void constructorRejectsBlankId() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount("", 0L, fixedClock()));
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount("   ", 0L, fixedClock()));
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount(null, 0L, fixedClock()));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount("a", -1L, fixedClock()));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new BankAccount("a", 0L, null));
    }

    @Test
    void constructorInitialState() {
        assertEquals("acct-1", account.id());
        assertEquals(0L, account.balanceCents());
        assertEquals(0L, account.overdraftLimitCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertTrue(account.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---------- deposit ----------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        account.deposit(1_000L);
        assertEquals(1_000L, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(1, history.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(0).type());
        assertEquals(1_000L, history.get(0).amountCents());
        assertEquals(1_000L, history.get(0).balanceAfterCents());
    }

    @Test
    void depositAtMaxIsAllowed() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void depositAboveMaxThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0L, account.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -100L})
    void depositNonPositiveThrows(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
    }

    @Test
    void depositOnClosedAccountThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(100L));
    }

    @Test
    void depositAllowedWhenFrozen() {
        account.freeze();
        account.deposit(500L);
        assertEquals(500L, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    // ---------- withdraw ----------

    @Test
    void withdrawDecreasesBalanceAndRecordsHistory() {
        account.deposit(1_000L);
        account.withdraw(400L);
        assertEquals(600L, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(2, history.size());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, history.get(1).type());
        assertEquals(400L, history.get(1).amountCents());
        assertEquals(600L, history.get(1).balanceAfterCents());
    }

    @Test
    void withdrawNonPositiveThrows() {
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(0L));
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(-5L));
    }

    @Test
    void withdrawToExactOverdraftLimitAllowed() {
        BankAccount acct = new BankAccount("a", 1_000L, fixedClock());
        acct.deposit(500L);
        acct.withdraw(1_500L);
        assertEquals(-1_000L, acct.balanceCents());
    }

    @Test
    void withdrawBelowOverdraftLimitThrowsWithShortfall() {
        BankAccount acct = new BankAccount("a", 1_000L, fixedClock());
        acct.deposit(500L);
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class,
                () -> acct.withdraw(1_501L));
        assertEquals(1L, ex.shortfallCents());
        assertEquals(500L, acct.balanceCents());
    }

    @Test
    void withdrawOnFrozenAccountThrows() {
        account.deposit(1_000L);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100L));
    }

    @Test
    void withdrawOnClosedAccountThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100L));
    }

    @Test
    void withdrawExceedingDailyLimitThrows() {
        account.deposit(1_000_000L);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertThrows(IllegalStateException.class, () -> account.withdraw(1L));
    }

    @Test
    void dailyLimitResetsWhenDateChanges() {
        MutableClock clock = new MutableClock(Instant.parse("2024-01-15T10:00:00Z"), ZONE);
        BankAccount acct = new BankAccount("a", 0L, clock);
        acct.deposit(1_000_000L);
        acct.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0L, acct.remainingDailyLimitCents());

        clock.setInstant(Instant.parse("2024-01-16T10:00:00Z"));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acct.remainingDailyLimitCents());
        acct.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0L, acct.remainingDailyLimitCents());
    }

    // ---------- transferTo ----------

    @Test
    void transferMovesMoneyAndRecordsBothHistories() {
        BankAccount source = new BankAccount("src", 0L, fixedClock());
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        source.deposit(1_000L);
        source.transferTo(target, 400L);

        assertEquals(600L, source.balanceCents());
        assertEquals(400L, target.balanceCents());

        List<BankAccount.Transaction> sourceHistory = source.history();
        assertEquals(2, sourceHistory.size());
        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, sourceHistory.get(1).type());
        assertEquals(400L, sourceHistory.get(1).amountCents());
        assertEquals(600L, sourceHistory.get(1).balanceAfterCents());

        List<BankAccount.Transaction> targetHistory = target.history();
        assertEquals(1, targetHistory.size());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN, targetHistory.get(0).type());
        assertEquals(400L, targetHistory.get(0).amountCents());
        assertEquals(400L, targetHistory.get(0).balanceAfterCents());
    }

    @Test
    void transferToNullThrows() {
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 100L));
    }

    @Test
    void transferToSelfThrows() {
        account.deposit(1_000L);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 100L));
    }

    @Test
    void transferNonPositiveThrows() {
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, 0L));
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, -1L));
    }

    @Test
    void transferFromFrozenThrows() {
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        account.deposit(1_000L);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100L));
        assertEquals(1_000L, account.balanceCents());
        assertEquals(0L, target.balanceCents());
    }

    @Test
    void transferToClosedTargetThrowsAndIsAtomic() {
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        target.close();
        account.deposit(1_000L);

        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100L));
        assertEquals(1_000L, account.balanceCents());
        assertEquals(0L, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferInsufficientFundsIsAtomic() {
        BankAccount source = new BankAccount("src", 100L, fixedClock());
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        source.deposit(50L);

        assertThrows(BankAccount.InsufficientFundsException.class,
                () -> source.transferTo(target, 200L));
        assertEquals(50L, source.balanceCents());
        assertEquals(0L, target.balanceCents());
        assertEquals(1, source.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferExceedingDailyLimitIsAtomic() {
        BankAccount source = new BankAccount("src", 0L, fixedClock());
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        source.deposit(1_000_000L);
        source.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 1L));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                source.remainingDailyLimitCents());
        assertEquals(1_000_000L - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, source.balanceCents());
        assertEquals(0L, target.balanceCents());
    }

    @Test
    void transferToFrozenTargetIsAllowed() {
        BankAccount target = new BankAccount("dst", 0L, fixedClock());
        target.freeze();
        account.deposit(1_000L);
        account.transferTo(target, 100L);
        assertEquals(900L, account.balanceCents());
        assertEquals(100L, target.balanceCents());
    }

    // ---------- applyMonthlyFee ----------

    @Test
    void monthlyFeeChargedWhenBelowMinimum() {
        account.deposit(50_000L);
        account.applyMonthlyFee();
        assertEquals(50_000L - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(2, history.size());
        assertEquals(BankAccount.TransactionType.FEE, history.get(1).type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, history.get(1).amountCents());
    }

    @Test
    void monthlyFeeNotChargedAtOrAboveMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFeeCanTakeBalanceBelowOverdraft() {
        BankAccount acct = new BankAccount("a", 0L, fixedClock());
        acct.deposit(100L);
        acct.applyMonthlyFee();
        assertEquals(100L - BankAccount.MONTHLY_FEE_CENTS, acct.balanceCents());
        assertTrue(acct.balanceCents() < 0L);
    }

    @Test
    void monthlyFeeIgnoredWhenClosed() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0L, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void monthlyFeeChargedWhenFrozen() {
        account.deposit(100L);
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(100L - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    @Test
    void monthlyFeeDoesNotCountTowardsDailyLimit() {
        account.deposit(100L);
        account.applyMonthlyFee();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---------- freeze / unfreeze ----------

    @Test
    void freezeActiveAccount() {
        account.freeze();
        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezeNonActiveThrows() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.freeze());

        BankAccount closed = new BankAccount("c", 0L, fixedClock());
        closed.close();
        assertThrows(IllegalStateException.class, () -> closed.freeze());
    }

    @Test
    void unfreezeFrozenAccount() {
        account.freeze();
        account.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeNonFrozenThrows() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    // ---------- close ----------

    @Test
    void closeWithZeroBalance() {
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeFrozenAccountWithZeroBalance() {
        account.freeze();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeWithNonZeroBalanceThrows() {
        account.deposit(100L);
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void closeTwiceThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void closedAccountCannotChangeStatus() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    // ---------- history ----------

    @Test
    void historyIsUnmodifiable() {
        account.deposit(100L);
        List<BankAccount.Transaction> history = account.history();
        assertThrows(UnsupportedOperationException.class,
                () -> history.add(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT, 1L, 1L)));
    }

    @Test
    void historyIsInChronologicalOrder() {
        account.deposit(1_000L);
        account.withdraw(200L);
        account.deposit(300L);
        List<BankAccount.Transaction> history = account.history();
        assertEquals(3, history.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(0).type());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, history.get(1).type());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(2).type());
        assertEquals(1_000L, history.get(0).balanceAfterCents());
        assertEquals(800L, history.get(1).balanceAfterCents());
        assertEquals(1_100L, history.get(2).balanceAfterCents());
    }

    @Test
    void remainingDailyLimitDecreasesAfterWithdrawals() {
        account.deposit(1_000_000L);
        account.withdraw(1_000L);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1_000L,
                account.remainingDailyLimitCents());
    }

    @Test
    void systemClockConstructorWorks() {
        BankAccount acct = new BankAccount("sys", 0L);
        assertEquals("sys", acct.id());
        assertEquals(BankAccount.Status.ACTIVE, acct.status());
    }
}
