package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import edu.neu.testgen.BankAccount.InsufficientFundsException;
import edu.neu.testgen.BankAccount.Status;
import edu.neu.testgen.BankAccount.Transaction;
import edu.neu.testgen.BankAccount.TransactionType;

class BankAccountTest {

    /** A mutable clock so tests can move time forward. */
    static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void set(Instant newInstant) {
            this.instant = newInstant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId z) {
            return new MutableClock(instant, z);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    private MutableClock clock;
    private BankAccount account;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2024-01-15T10:00:00Z"), ZoneOffset.UTC);
        account = new BankAccount("ACC-1", 0, clock);
    }

    private BankAccount newAccount(String id, long overdraft) {
        return new BankAccount(id, overdraft, clock);
    }

    // ---------- Construction ----------

    @Test
    void constructorSetsInitialState() {
        BankAccount a = new BankAccount("X", 1234, clock);
        assertEquals("X", a.id());
        assertEquals(0, a.balanceCents());
        assertEquals(Status.ACTIVE, a.status());
        assertEquals(1234, a.overdraftLimitCents());
        assertTrue(a.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void constructorWithSystemClockWorks() {
        BankAccount a = new BankAccount("SYS", 0);
        assertEquals("SYS", a.id());
        assertEquals(Status.ACTIVE, a.status());
        a.deposit(100);
        assertEquals(100, a.balanceCents());
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, clock));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
    void constructorRejectsBlankId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("X", -1, clock));
    }

    @Test
    void constructorAcceptsZeroOverdraft() {
        assertDoesNotThrow(() -> new BankAccount("X", 0, clock));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount("X", 0, null));
    }

    // ---------- Deposit ----------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        account.deposit(1000);
        assertEquals(1000, account.balanceCents());
        List<Transaction> h = account.history();
        assertEquals(1, h.size());
        assertEquals(new Transaction(TransactionType.DEPOSIT, 1000, 1000), h.get(0));
    }

    @Test
    void multipleDepositsAccumulate() {
        account.deposit(100);
        account.deposit(250);
        assertEquals(350, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(350, account.history().get(1).balanceAfterCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
    void depositRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositAtMaxIsAllowed() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void depositAboveMaxIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositAllowedWhenFrozen() {
        account.freeze();
        account.deposit(500);
        assertEquals(500, account.balanceCents());
    }

    @Test
    void depositRejectedWhenClosed() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(100));
        assertEquals(0, account.balanceCents());
    }

    @Test
    void depositInvalidAmountOnClosedAccountThrowsIllegalArgument() {
        account.close();
        // amount validation happens before status check
        assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
    }

    // ---------- Withdraw ----------

    @Test
    void withdrawDecreasesBalanceAndRecordsHistory() {
        account.deposit(1000);
        account.withdraw(300);
        assertEquals(700, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(new Transaction(TransactionType.WITHDRAWAL, 300, 700), account.history().get(1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -500})
    void withdrawRejectsNonPositiveAmounts(long amount) {
        account.deposit(1000);
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdrawEntireBalanceAllowed() {
        account.deposit(1000);
        account.withdraw(1000);
        assertEquals(0, account.balanceCents());
    }

    @Test
    void withdrawBeyondBalanceWithNoOverdraftThrows() {
        account.deposit(100);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> account.withdraw(101));
        assertEquals(1, ex.shortfallCents());
        assertEquals(100, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void insufficientFundsExceptionIsRuntimeExceptionWithMessage() {
        InsufficientFundsException ex = new InsufficientFundsException(42);
        assertEquals(42, ex.shortfallCents());
        assertInstanceOf(RuntimeException.class, ex);
        assertTrue(ex.getMessage().contains("42"));
    }

    @Test
    void withdrawToExactlyOverdraftLimitAllowed() {
        BankAccount a = newAccount("OD", 200);
        a.withdraw(200);
        assertEquals(-200, a.balanceCents());
    }

    @Test
    void withdrawBelowOverdraftLimitThrowsWithShortfall() {
        BankAccount a = newAccount("OD", 200);
        a.deposit(50);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> a.withdraw(300));
        // newBalance = -250, limit -200, shortfall = 50
        assertEquals(50, ex.shortfallCents());
        assertEquals(50, a.balanceCents());
    }

    @Test
    void withdrawRejectedWhenFrozen() {
        account.deposit(1000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdrawRejectedWhenClosed() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    // ---------- Daily limit ----------

    @Test
    void dailyLimitExactlyReachedIsAllowed() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitExceededInSingleWithdrawalThrows() {
        BankAccount a = newAccount("D", 1_000_000);
        assertThrows(IllegalStateException.class,
                () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        assertEquals(0, a.balanceCents());
    }

    @Test
    void dailyLimitAccumulatesAcrossWithdrawals() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(30_000);
        assertEquals(20_000, a.remainingDailyLimitCents());
        a.withdraw(20_000);
        assertEquals(0, a.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        assertEquals(-50_000, a.balanceCents());
    }

    @Test
    void dailyLimitResetsWhenDateChanges() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(50_000);
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        clock.set(Instant.parse("2024-01-16T10:00:00Z"));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        assertDoesNotThrow(() -> a.withdraw(50_000));
    }

    @Test
    void dailyLimitDoesNotResetWithinSameDay() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(50_000);
        clock.set(Instant.parse("2024-01-15T23:59:59Z"));
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
    }

    @Test
    void failedWithdrawalDoesNotConsumeDailyLimit() {
        account.deposit(100);
        assertThrows(InsufficientFundsException.class, () -> account.withdraw(200));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitCheckedBeforeOverdraft() {
        // Both rules would fail; daily limit is checked first.
        assertThrows(IllegalStateException.class,
                () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
    }

    @Test
    void depositsDoNotAffectDailyLimit() {
        account.deposit(100_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---------- Transfer ----------

    @Test
    void transferMovesMoneyAndRecordsHistoryOnBoth() {
        BankAccount target = newAccount("T", 0);
        account.deposit(1000);
        account.transferTo(target, 400);

        assertEquals(600, account.balanceCents());
        assertEquals(400, target.balanceCents());
        assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 400, 600),
                account.history().get(1));
        assertEquals(new Transaction(TransactionType.TRANSFER_IN, 400, 400),
                target.history().get(0));
    }

    @Test
    void transferCountsTowardsSenderDailyLimitOnly() {
        BankAccount target = newAccount("T", 0);
        account.deposit(100_000);
        account.transferTo(target, 20_000);
        assertEquals(30_000, account.remainingDailyLimitCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());
    }

    @Test
    void transferToNullThrowsNullPointerException() {
        account.deposit(100);
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 50));
    }

    @Test
    void transferToSelfThrowsIllegalArgument() {
        account.deposit(100);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 50));
        assertEquals(100, account.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -10})
    void transferRejectsNonPositiveAmount(long amount) {
        BankAccount target = newAccount("T", 0);
        account.deposit(100);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, amount));
        assertEquals(100, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferInsufficientFundsIsAtomic() {
        BankAccount target = newAccount("T", 0);
        account.deposit(100);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> account.transferTo(target, 150));
        assertEquals(50, ex.shortfallCents());
        assertEquals(100, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferExceedingDailyLimitIsAtomic() {
        BankAccount target = newAccount("T", 0);
        BankAccount sender = newAccount("S", 1_000_000);
        assertThrows(IllegalStateException.class,
                () -> sender.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        assertEquals(0, sender.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferFromFrozenAccountRejected() {
        BankAccount target = newAccount("T", 0);
        account.deposit(1000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
        assertEquals(1000, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferFromClosedAccountRejected() {
        BankAccount target = newAccount("T", 0);
        account.close();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
    }

    @Test
    void transferToFrozenAccountAllowed() {
        BankAccount target = newAccount("T", 0);
        target.freeze();
        account.deposit(1000);
        account.transferTo(target, 300);
        assertEquals(700, account.balanceCents());
        assertEquals(300, target.balanceCents());
    }

    @Test
    void transferToClosedAccountRejectedAtomically() {
        BankAccount target = newAccount("T", 0);
        target.close();
        account.deposit(1000);
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 300));
        assertEquals(1000, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void transferWithOverdraftAllowedToLimit() {
        BankAccount sender = newAccount("S", 100);
        BankAccount target = newAccount("T", 0);
        sender.transferTo(target, 100);
        assertEquals(-100, sender.balanceCents());
        assertEquals(100, target.balanceCents());
    }

    // ---------- Monthly fee ----------

    @Test
    void feeChargedWhenBalanceBelowMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS,
                account.balanceCents());
        Transaction last = account.history().get(account.history().size() - 1);
        assertEquals(TransactionType.FEE, last.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, last.amountCents());
        assertEquals(account.balanceCents(), last.balanceAfterCents());
    }

    @Test
    void feeNotChargedWhenBalanceEqualsMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void feeNotChargedWhenBalanceAboveMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, account.balanceCents());
    }

    @Test
    void feeChargedOnZeroBalanceAccountGoesNegativeBeyondOverdraft() {
        // overdraft limit is 0, fee still charged
        account.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void feeChargedEvenWhenAlreadyAtOverdraftLimit() {
        BankAccount a = newAccount("OD", 100);
        a.withdraw(100);
        a.applyMonthlyFee();
        assertEquals(-100 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
    }

    @Test
    void feeDoesNotCountTowardsDailyLimit() {
        account.applyMonthlyFee();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void feeChargedWhenFrozen() {
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void feeIgnoredWhenClosed() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    // ---------- Status transitions ----------

    @Test
    void freezeMovesActiveToFrozen() {
        account.freeze();
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void freezeFrozenThrows() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void freezeClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void unfreezeMovesFrozenToActive() {
        account.freeze();
        account.unfreeze();
        assertEquals(Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeActiveThrows() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertEquals(Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void closeFromActiveWithZeroBalance() {
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void closeFromFrozenWithZeroBalance() {
        account.freeze();
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void closeWithPositiveBalanceThrows() {
        account.deposit(1);
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.ACTIVE, account.status());
    }

    @Test
    void closeWithNegativeBalanceThrows() {
        BankAccount a = newAccount("OD", 100);
        a.withdraw(10);
        assertThrows(IllegalStateException.class, a::close);
        assertEquals(Status.ACTIVE, a.status());
    }

    @Test
    void closeFrozenWithNonZeroBalanceThrows() {
        account.deposit(100);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void closeAlreadyClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void closedAccountCanNeverChangeStatus() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void activeAccountCanWithdrawAgainAfterUnfreeze() {
        account.deposit(1000);
        account.freeze();
        account.unfreeze();
        account.withdraw(100);
        assertEquals(900, account.balanceCents());
    }

    @Test
    void canCloseAfterWithdrawingEverything() {
        account.deposit(1000);
        account.withdraw(1000);
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    // ---------- History ----------

    @Test
    void historyIsUnmodifiable() {
        account.deposit(100);
        List<Transaction> h = account.history();
        assertThrows(UnsupportedOperationException.class, () -> h.clear());
        assertThrows(UnsupportedOperationException.class,
                () -> h.add(new Transaction(TransactionType.DEPOSIT, 1, 1)));
    }

    @Test
    void historyViewReflectsLaterChanges() {
        List<Transaction> h = account.history();
        assertTrue(h.isEmpty());
        account.deposit(100);
        assertEquals(1, h.size());
    }

    @Test
    void historyRecordsOperationsInOrder() {
        BankAccount target = newAccount("T", 0);
        account.deposit(1000);
        account.withdraw(100);
        account.transferTo(target, 200);
        account.applyMonthlyFee();

        List<Transaction> h = account.history();
        assertEquals(4, h.size());
        assertEquals(TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(TransactionType.WITHDRAWAL, h.get(1).type());
        assertEquals(TransactionType.TRANSFER_OUT, h.get(2).type());
        assertEquals(TransactionType.FEE, h.get(3).type());
        assertEquals(1000, h.get(0).balanceAfterCents());
        assertEquals(900, h.get(1).balanceAfterCents());
        assertEquals(700, h.get(2).balanceAfterCents());
        assertEquals(695, h.get(3).balanceAfterCents());
    }

    @Test
    void failedOperationsAreNotRecorded() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(-1));
        assertThrows(InsufficientFundsException.class, () -> account.withdraw(10));
        assertTrue(account.history().isEmpty());
    }

    @Test
    void transactionRecordEqualityAndAccessors() {
        Transaction t = new Transaction(TransactionType.DEPOSIT, 10, 20);
        assertEquals(TransactionType.DEPOSIT, t.type());
        assertEquals(10, t.amountCents());
        assertEquals(20, t.balanceAfterCents());
        assertEquals(new Transaction(TransactionType.DEPOSIT, 10, 20), t);
        assertNotEquals(new Transaction(TransactionType.FEE, 10, 20), t);
    }

    // ---------- Remaining daily limit ----------

    @Test
    void remainingDailyLimitDecreasesWithWithdrawals() {
        account.deposit(100_000);
        account.withdraw(12_345);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 12_345,
                account.remainingDailyLimitCents());
    }

    @Test
    void remainingDailyLimitResetsOnNewDayEvenWithoutWithdrawal() {
        account.deposit(100_000);
        account.withdraw(10_000);
        clock.set(Instant.parse("2024-02-01T00:00:00Z"));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitUsesClockZoneForCalendarDay() {
        // 23:30 UTC on Jan 15 is already Jan 16 in UTC+2
        MutableClock zoned = new MutableClock(Instant.parse("2024-01-15T21:30:00Z"),
                ZoneOffset.ofHours(2));
        BankAccount a = new BankAccount("Z", 1_000_000, zoned);
        a.withdraw(50_000);
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        // 22:30Z => 00:30 local next day
        zoned.set(Instant.parse("2024-01-15T22:30:00Z"));
        assertDoesNotThrow(() -> a.withdraw(1));
    }
}
