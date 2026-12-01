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

    /** A clock whose instant can be moved, for testing the daily limit. */
    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void advanceDays(long days) {
            instant = instant.plusSeconds(days * 24 * 60 * 60);
        }

        void set(Instant newInstant) {
            instant = newInstant;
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

    private MutableClock clock;
    private BankAccount account;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2024-03-15T12:00:00Z"), ZoneOffset.UTC);
        account = new BankAccount("A1", 0, clock);
    }

    private BankAccount newAccount(String id, long overdraft) {
        return new BankAccount(id, overdraft, clock);
    }

    // ---------- Constructor ----------

    @Test
    void constructor_setsInitialState() {
        BankAccount a = new BankAccount("X", 1234, clock);
        assertEquals("X", a.id());
        assertEquals(1234, a.overdraftLimitCents());
        assertEquals(0, a.balanceCents());
        assertEquals(Status.ACTIVE, a.status());
        assertTrue(a.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void constructor_systemClockVariantWorks() {
        BankAccount a = new BankAccount("S", 0);
        assertEquals("S", a.id());
        assertEquals(Status.ACTIVE, a.status());
        a.deposit(100);
        assertEquals(100, a.balanceCents());
    }

    @Test
    void constructor_zeroOverdraftAllowed() {
        assertDoesNotThrow(() -> new BankAccount("X", 0, clock));
    }

    @Test
    void constructor_nullIdThrows() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, clock));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
    void constructor_blankIdThrows(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
    }

    @Test
    void constructor_negativeOverdraftThrows() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("X", -1, clock));
    }

    @Test
    void constructor_nullClockThrows() {
        assertThrows(NullPointerException.class, () -> new BankAccount("X", 0, null));
    }

    // ---------- Deposit ----------

    @Test
    void deposit_increasesBalanceAndRecordsHistory() {
        account.deposit(1500);
        assertEquals(1500, account.balanceCents());
        List<Transaction> h = account.history();
        assertEquals(1, h.size());
        assertEquals(new Transaction(TransactionType.DEPOSIT, 1500, 1500), h.get(0));
    }

    @Test
    void deposit_multipleAccumulate() {
        account.deposit(100);
        account.deposit(250);
        assertEquals(350, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(350, account.history().get(1).balanceAfterCents());
    }

    @Test
    void deposit_minimumAmountOneCent() {
        account.deposit(1);
        assertEquals(1, account.balanceCents());
    }

    @Test
    void deposit_exactlyMaxAllowed() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void deposit_aboveMaxThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
    void deposit_nonPositiveThrows(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void deposit_allowedWhenFrozen() {
        account.freeze();
        account.deposit(500);
        assertEquals(500, account.balanceCents());
    }

    @Test
    void deposit_closedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(100));
        assertEquals(0, account.balanceCents());
    }

    @Test
    void deposit_invalidAmountReportedBeforeStatusProblem() {
        account.close();
        assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
    }

    // ---------- Withdraw ----------

    @Test
    void withdraw_decreasesBalanceAndRecordsHistory() {
        account.deposit(1000);
        account.withdraw(400);
        assertEquals(600, account.balanceCents());
        List<Transaction> h = account.history();
        assertEquals(2, h.size());
        assertEquals(new Transaction(TransactionType.WITHDRAWAL, 400, 600), h.get(1));
    }

    @Test
    void withdraw_entireBalanceToZero() {
        account.deposit(300);
        account.withdraw(300);
        assertEquals(0, account.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -500})
    void withdraw_nonPositiveThrows(long amount) {
        account.deposit(1000);
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdraw_noOverdraftBelowZeroThrowsWithShortfall() {
        account.deposit(100);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> account.withdraw(150));
        assertEquals(50, ex.shortfallCents());
        assertEquals(100, account.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(ex.getMessage().contains("50"));
    }

    @Test
    void withdraw_insufficientFundsIsRuntimeException() {
        assertTrue(RuntimeException.class.isAssignableFrom(InsufficientFundsException.class));
        assertEquals(77, new InsufficientFundsException(77).shortfallCents());
    }

    @Test
    void withdraw_toExactlyOverdraftLimitAllowed() {
        BankAccount a = newAccount("OD", 200);
        a.deposit(100);
        a.withdraw(300);
        assertEquals(-200, a.balanceCents());
    }

    @Test
    void withdraw_oneCentBelowOverdraftLimitThrows() {
        BankAccount a = newAccount("OD", 200);
        a.deposit(100);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> a.withdraw(301));
        assertEquals(1, ex.shortfallCents());
        assertEquals(100, a.balanceCents());
    }

    @Test
    void withdraw_overdraftFromEmptyAccount() {
        BankAccount a = newAccount("OD", 150);
        a.withdraw(150);
        assertEquals(-150, a.balanceCents());
        assertThrows(InsufficientFundsException.class, () -> a.withdraw(1));
    }

    @Test
    void withdraw_frozenThrows() {
        account.deposit(1000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdraw_closedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    @Test
    void withdraw_invalidAmountReportedBeforeStatusProblem() {
        account.freeze();
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(0));
    }

    // ---------- Daily withdrawal limit ----------

    @Test
    void dailyLimit_exactlyAtLimitAllowed() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_singleWithdrawalOverLimitThrowsIllegalState() {
        BankAccount a = newAccount("D", 1_000_000);
        assertThrows(IllegalStateException.class,
                () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        assertEquals(0, a.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_cumulativeWithdrawalsOverLimitThrow() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(30_000);
        a.withdraw(20_000);
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        assertEquals(-50_000, a.balanceCents());
    }

    @Test
    void dailyLimit_remainingDecreases() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(12_345);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 12_345, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_failedWithdrawalDoesNotCount() {
        BankAccount a = newAccount("D", 0);
        a.deposit(100);
        assertThrows(InsufficientFundsException.class, () -> a.withdraw(200));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_resetsWhenDateChanges() {
        BankAccount a = newAccount("D", 1_000_000);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        clock.advanceDays(1);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(-2 * BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.balanceCents());
    }

    @Test
    void dailyLimit_doesNotResetWithinSameDay() {
        BankAccount a = newAccount("D", 1_000_000);
        clock.set(Instant.parse("2024-03-15T00:00:00Z"));
        a.withdraw(40_000);
        clock.set(Instant.parse("2024-03-15T23:59:59Z"));
        assertEquals(10_000, a.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> a.withdraw(10_001));
    }

    @Test
    void dailyLimit_resetsAtMidnightBoundary() {
        BankAccount a = newAccount("D", 1_000_000);
        clock.set(Instant.parse("2024-03-15T23:59:59Z"));
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        clock.set(Instant.parse("2024-03-16T00:00:00Z"));
        assertDoesNotThrow(() -> a.withdraw(1));
    }

    @Test
    void dailyLimit_unusedAccountReportsFullLimit() {
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        clock.advanceDays(5);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_checkedBeforeInsufficientFunds() {
        // amount exceeds both the daily limit and the balance: daily limit error comes first
        assertThrows(IllegalStateException.class,
                () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
    }

    @Test
    void dailyLimit_usesClockZone() {
        // 23:30 UTC on Mar 15 is already Mar 16 in UTC+2
        MutableClock zoned = new MutableClock(Instant.parse("2024-03-15T21:30:00Z"), ZoneOffset.ofHours(2));
        BankAccount a = new BankAccount("Z", 1_000_000, zoned);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, a.remainingDailyLimitCents());
        zoned.set(Instant.parse("2024-03-15T22:30:00Z")); // 00:30 next day at UTC+2
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    // ---------- Transfers ----------

    @Test
    void transfer_movesMoneyAndRecordsBothHistories() {
        BankAccount target = newAccount("B", 0);
        account.deposit(1000);
        account.transferTo(target, 300);

        assertEquals(700, account.balanceCents());
        assertEquals(300, target.balanceCents());

        Transaction out = account.history().get(1);
        assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 300, 700), out);
        assertEquals(1, target.history().size());
        assertEquals(new Transaction(TransactionType.TRANSFER_IN, 300, 300), target.history().get(0));
    }

    @Test
    void transfer_countsTowardsSenderDailyLimit() {
        BankAccount target = newAccount("B", 0);
        BankAccount sender = newAccount("S", 1_000_000);
        sender.transferTo(target, 30_000);
        assertEquals(20_000, sender.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> sender.withdraw(20_001));
    }

    @Test
    void transfer_doesNotCountTowardsReceiverDailyLimit() {
        BankAccount target = newAccount("B", 0);
        BankAccount sender = newAccount("S", 1_000_000);
        sender.transferTo(target, 30_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());
    }

    @Test
    void transfer_senderMayGoIntoOverdraft() {
        BankAccount sender = newAccount("S", 100);
        BankAccount target = newAccount("T", 0);
        sender.transferTo(target, 100);
        assertEquals(-100, sender.balanceCents());
        assertEquals(100, target.balanceCents());
    }

    @Test
    void transfer_nullTargetThrowsNpe() {
        account.deposit(100);
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 50));
        assertEquals(100, account.balanceCents());
    }

    @Test
    void transfer_toSelfThrows() {
        account.deposit(100);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 50));
        assertEquals(100, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -1000})
    void transfer_nonPositiveAmountThrows(long amount) {
        BankAccount target = newAccount("B", 0);
        account.deposit(100);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, amount));
        assertEquals(100, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transfer_insufficientFundsIsAtomic() {
        BankAccount target = newAccount("B", 0);
        account.deposit(100);
        InsufficientFundsException ex =
                assertThrows(InsufficientFundsException.class, () -> account.transferTo(target, 175));
        assertEquals(75, ex.shortfallCents());
        assertEquals(100, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void transfer_dailyLimitExceededIsAtomic() {
        BankAccount sender = newAccount("S", 1_000_000);
        BankAccount target = newAccount("T", 0);
        assertThrows(IllegalStateException.class,
                () -> sender.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        assertEquals(0, sender.balanceCents());
        assertEquals(0, target.balanceCents());
        assertTrue(sender.history().isEmpty());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transfer_fromFrozenSenderThrowsAndIsAtomic() {
        BankAccount target = newAccount("B", 0);
        account.deposit(500);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
        assertEquals(500, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transfer_fromClosedSenderThrows() {
        BankAccount target = newAccount("B", 0);
        account.close();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
    }

    @Test
    void transfer_toFrozenTargetAllowed() {
        BankAccount target = newAccount("B", 0);
        target.freeze();
        account.deposit(500);
        account.transferTo(target, 200);
        assertEquals(300, account.balanceCents());
        assertEquals(200, target.balanceCents());
    }

    @Test
    void transfer_toClosedTargetThrowsAndIsAtomic() {
        BankAccount target = newAccount("B", 0);
        target.close();
        account.deposit(500);
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 200));
        assertEquals(500, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---------- Monthly fee ----------

    @Test
    void fee_chargedWhenBelowMinimum() {
        account.deposit(5000);
        account.applyMonthlyFee();
        assertEquals(5000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        Transaction last = account.history().get(account.history().size() - 1);
        assertEquals(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS,
                5000 - BankAccount.MONTHLY_FEE_CENTS), last);
    }

    @Test
    void fee_chargedOnZeroBalance() {
        account.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    @Test
    void fee_notChargedAtExactlyMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void fee_chargedOneCentBelowMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS,
                account.balanceCents());
    }

    @Test
    void fee_notChargedAboveMinimum() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void fee_canPushBalanceBelowOverdraftLimit() {
        BankAccount a = newAccount("OD", 100);
        a.withdraw(100);
        a.applyMonthlyFee();
        assertEquals(-100 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
    }

    @Test
    void fee_doesNotCountTowardsDailyLimit() {
        BankAccount a = newAccount("D", 1_000_000);
        a.applyMonthlyFee();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        assertDoesNotThrow(() -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS));
    }

    @Test
    void fee_chargedWhenFrozen() {
        account.deposit(1000);
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(1000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    @Test
    void fee_ignoredWhenClosed() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void fee_canBeAppliedRepeatedly() {
        account.applyMonthlyFee();
        account.applyMonthlyFee();
        assertEquals(-2 * BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertEquals(2, account.history().size());
    }

    // ---------- Status transitions ----------

    @Test
    void freeze_fromActiveSucceeds() {
        account.freeze();
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void freeze_fromFrozenThrows() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void freeze_fromClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void unfreeze_fromFrozenSucceeds() {
        account.freeze();
        account.unfreeze();
        assertEquals(Status.ACTIVE, account.status());
        account.deposit(100);
        assertDoesNotThrow(() -> account.withdraw(50));
    }

    @Test
    void unfreeze_fromActiveThrows() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertEquals(Status.ACTIVE, account.status());
    }

    @Test
    void unfreeze_fromClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void close_fromActiveWithZeroBalance() {
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void close_fromFrozenWithZeroBalance() {
        account.freeze();
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void close_withPositiveBalanceThrows() {
        account.deposit(1);
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.ACTIVE, account.status());
    }

    @Test
    void close_withNegativeBalanceThrows() {
        BankAccount a = newAccount("OD", 100);
        a.withdraw(50);
        assertThrows(IllegalStateException.class, () -> a.close());
        assertEquals(Status.ACTIVE, a.status());
    }

    @Test
    void close_frozenWithNonZeroBalanceThrows() {
        account.deposit(100);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.FROZEN, account.status());
    }

    @Test
    void close_alreadyClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void close_afterWithdrawingEverything() {
        account.deposit(400);
        account.withdraw(400);
        account.close();
        assertEquals(Status.CLOSED, account.status());
    }

    @Test
    void close_isPermanent() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertThrows(IllegalStateException.class, () -> account.close());
        assertEquals(Status.CLOSED, account.status());
    }

    // ---------- History ----------

    @Test
    void history_isUnmodifiable() {
        account.deposit(100);
        List<Transaction> h = account.history();
        assertThrows(UnsupportedOperationException.class, () -> h.add(null));
        assertThrows(UnsupportedOperationException.class, () -> h.remove(0));
        assertThrows(UnsupportedOperationException.class, h::clear);
    }

    @Test
    void history_viewReflectsLaterChanges() {
        List<Transaction> h = account.history();
        assertTrue(h.isEmpty());
        account.deposit(100);
        assertEquals(1, h.size());
    }

    @Test
    void history_recordsOperationsInOrder() {
        BankAccount target = newAccount("B", 0);
        account.deposit(2000);
        account.withdraw(500);
        account.transferTo(target, 300);
        account.applyMonthlyFee();

        List<Transaction> h = account.history();
        assertEquals(4, h.size());
        assertEquals(TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(TransactionType.WITHDRAWAL, h.get(1).type());
        assertEquals(TransactionType.TRANSFER_OUT, h.get(2).type());
        assertEquals(TransactionType.FEE, h.get(3).type());
        assertEquals(2000, h.get(0).balanceAfterCents());
        assertEquals(1500, h.get(1).balanceAfterCents());
        assertEquals(1200, h.get(2).balanceAfterCents());
        assertEquals(1195, h.get(3).balanceAfterCents());
        assertEquals(500, h.get(3).amountCents());
    }

    @Test
    void history_notRecordedForFailedOperations() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
        assertThrows(InsufficientFundsException.class, () -> account.withdraw(10));
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void history_statusChangesAreNotRecorded() {
        account.freeze();
        account.unfreeze();
        account.close();
        assertTrue(account.history().isEmpty());
    }

    @Test
    void transaction_recordEqualityAndAccessors() {
        Transaction t = new Transaction(TransactionType.DEPOSIT, 10, 20);
        assertEquals(TransactionType.DEPOSIT, t.type());
        assertEquals(10, t.amountCents());
        assertEquals(20, t.balanceAfterCents());
        assertEquals(t, new Transaction(TransactionType.DEPOSIT, 10, 20));
        assertNotEquals(t, new Transaction(TransactionType.FEE, 10, 20));
    }

    // ---------- Constants ----------

    @Test
    void constants_haveDocumentedValues() {
        assertEquals(1_000_000L, BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(50_000L, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(100_000L, BankAccount.MINIMUM_BALANCE_CENTS);
        assertEquals(500L, BankAccount.MONTHLY_FEE_CENTS);
    }
}
