package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    private static final Instant START = Instant.parse("2024-03-10T12:00:00Z");

    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START, ZoneOffset.UTC);
    }

    // ---------- helpers ----------

    private BankAccount account() {
        return new BankAccount("ACC-1", 0, clock);
    }

    private BankAccount account(long overdraftCents) {
        return new BankAccount("ACC-1", overdraftCents, clock);
    }

    private BankAccount accountWithBalance(long overdraftCents, long depositCents) {
        BankAccount a = account(overdraftCents);
        a.deposit(depositCents);
        return a;
    }

    /** A clock whose instant can be moved forward in tests. */
    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void advanceDays(long days) {
            instant = instant.plus(Duration.ofDays(days));
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId newZone) {
            return new MutableClock(instant, newZone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    // ---------- constructor ----------

    @Test
    void constructorSetsInitialState() {
        BankAccount a = new BankAccount("ACC-1", 2_500, clock);

        assertEquals("ACC-1", a.id());
        assertEquals(0L, a.balanceCents());
        assertEquals(2_500L, a.overdraftLimitCents());
        assertEquals(BankAccount.Status.ACTIVE, a.status());
        assertTrue(a.history().isEmpty());
    }

    @Test
    void defaultClockConstructorCreatesUsableAccount() {
        BankAccount a = new BankAccount("SYS-1", 0);

        assertNotNull(a);
        assertEquals(0L, a.balanceCents());
        a.deposit(100);
        assertEquals(100L, a.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    void constructorRejectsBlankId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, clock));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("ACC-1", -1, clock));
    }

    @Test
    void constructorAllowsZeroOverdraft() {
        BankAccount a = new BankAccount("ACC-1", 0, clock);
        assertEquals(0L, a.overdraftLimitCents());
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount("ACC-1", 0, null));
    }

    // ---------- deposit ----------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        BankAccount a = account();

        a.deposit(5_000);

        assertEquals(5_000L, a.balanceCents());
        assertEquals(1, a.history().size());
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 5_000, 5_000),
                a.history().get(0));
    }

    @Test
    void depositOfExactMaximumIsAllowed() {
        BankAccount a = account();

        a.deposit(BankAccount.MAX_DEPOSIT_CENTS);

        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, a.balanceCents());
    }

    @Test
    void depositAboveMaximumIsRejected() {
        BankAccount a = account();

        assertThrows(IllegalArgumentException.class,
                () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0L, a.balanceCents());
        assertTrue(a.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
    void depositNonPositiveAmountIsRejected(long cents) {
        BankAccount a = account();

        assertThrows(IllegalArgumentException.class, () -> a.deposit(cents));
        assertEquals(0L, a.balanceCents());
        assertTrue(a.history().isEmpty());
    }

    @Test
    void depositIsAllowedWhenFrozen() {
        BankAccount a = account();
        a.freeze();

        a.deposit(1_000);

        assertEquals(1_000L, a.balanceCents());
    }

    @Test
    void depositIsRejectedWhenClosed() {
        BankAccount a = account();
        a.close();

        assertThrows(IllegalStateException.class, () -> a.deposit(100));
        assertEquals(0L, a.balanceCents());
    }

    // ---------- withdraw ----------

    @Test
    void withdrawReducesBalanceAndRecordsHistory() {
        BankAccount a = accountWithBalance(0, 10_000);

        a.withdraw(4_000);

        assertEquals(6_000L, a.balanceCents());
        List<BankAccount.Transaction> h = a.history();
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.WITHDRAWAL, 4_000, 6_000),
                h.get(h.size() - 1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
    void withdrawNonPositiveAmountIsRejected(long cents) {
        BankAccount a = accountWithBalance(0, 1_000);

        assertThrows(IllegalArgumentException.class, () -> a.withdraw(cents));
        assertEquals(1_000L, a.balanceCents());
    }

    @Test
    void withdrawCanGoDownToExactlyNegativeOverdraftLimit() {
        BankAccount a = accountWithBalance(2_000, 1_000);

        a.withdraw(3_000);

        assertEquals(-2_000L, a.balanceCents());
    }

    @Test
    void withdrawBelowOverdraftLimitThrowsInsufficientFunds() {
        BankAccount a = accountWithBalance(2_000, 1_000);

        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class, () -> a.withdraw(3_500));

        assertEquals(500L, ex.shortfallCents());
        assertEquals(1_000L, a.balanceCents());
        assertEquals(1, a.history().size());
    }

    @Test
    void withdrawWithZeroOverdraftFailsForAnyAmountAboveBalance() {
        BankAccount a = accountWithBalance(0, 1_000);

        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class, () -> a.withdraw(1_001));

        assertEquals(1L, ex.shortfallCents());
        assertEquals(1_000L, a.balanceCents());
    }

    @Test
    void withdrawIsRejectedWhenFrozen() {
        BankAccount a = accountWithBalance(0, 1_000);
        a.freeze();

        assertThrows(IllegalStateException.class, () -> a.withdraw(100));
        assertEquals(1_000L, a.balanceCents());
    }

    @Test
    void withdrawIsRejectedWhenClosed() {
        BankAccount a = account();
        a.close();

        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
    }

    @Test
    void withdrawOfExactDailyLimitIsAllowed() {
        BankAccount a = accountWithBalance(0, 60_000);

        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertEquals(0L, a.remainingDailyLimitCents());
        assertEquals(10_000L, a.balanceCents());
    }

    @Test
    void withdrawAboveDailyLimitIsRejected() {
        BankAccount a = accountWithBalance(0, 60_000);

        assertThrows(IllegalStateException.class,
                () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        assertEquals(60_000L, a.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitAccumulatesAcrossWithdrawals() {
        BankAccount a = accountWithBalance(0, 100_000);

        a.withdraw(30_000);
        a.withdraw(20_000);

        assertEquals(0L, a.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
    }

    @Test
    void failedWithdrawalDoesNotConsumeDailyLimit() {
        BankAccount a = accountWithBalance(0, 10_000);

        assertThrows(BankAccount.InsufficientFundsException.class, () -> a.withdraw(20_000));

        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitResetsWhenDateChanges() {
        BankAccount a = accountWithBalance(0, 100_000);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0L, a.remainingDailyLimitCents());

        clock.advanceDays(1);

        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0L, a.balanceCents());
    }

    @Test
    void remainingDailyLimitStartsAtFullLimit() {
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account().remainingDailyLimitCents());
    }

    // ---------- transfer ----------

    @Test
    void transferMovesMoneyAndRecordsBothSides() {
        BankAccount from = accountWithBalance(0, 10_000);
        BankAccount to = account();

        from.transferTo(to, 4_000);

        assertEquals(6_000L, from.balanceCents());
        assertEquals(4_000L, to.balanceCents());

        List<BankAccount.Transaction> fromHistory = from.history();
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.TRANSFER_OUT, 4_000, 6_000),
                fromHistory.get(fromHistory.size() - 1));

        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.TRANSFER_IN, 4_000, 4_000),
                to.history().get(0));
    }

    @Test
    void transferToNullTargetThrowsNullPointerException() {
        BankAccount from = accountWithBalance(0, 1_000);

        assertThrows(NullPointerException.class, () -> from.transferTo(null, 100));
        assertEquals(1_000L, from.balanceCents());
    }

    @Test
    void transferToSameAccountIsRejected() {
        BankAccount a = accountWithBalance(0, 1_000);

        assertThrows(IllegalArgumentException.class, () -> a.transferTo(a, 100));
        assertEquals(1_000L, a.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, Long.MIN_VALUE})
    void transferNonPositiveAmountIsRejected(long cents) {
        BankAccount from = accountWithBalance(0, 1_000);
        BankAccount to = account();

        assertThrows(IllegalArgumentException.class, () -> from.transferTo(to, cents));
        assertEquals(1_000L, from.balanceCents());
        assertEquals(0L, to.balanceCents());
    }

    @Test
    void transferIsRejectedWhenSenderFrozen() {
        BankAccount from = accountWithBalance(0, 1_000);
        BankAccount to = account();
        from.freeze();

        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 100));
        assertEquals(1_000L, from.balanceCents());
        assertEquals(0L, to.balanceCents());
    }

    @Test
    void transferIsRejectedWhenReceiverClosedAndSenderUnchanged() {
        BankAccount from = accountWithBalance(0, 1_000);
        BankAccount to = account();
        to.close();

        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 100));
        assertEquals(1_000L, from.balanceCents());
        assertEquals(1, from.history().size());
        assertTrue(to.history().isEmpty());
    }

    @Test
    void transferToFrozenReceiverIsAllowed() {
        BankAccount from = accountWithBalance(0, 1_000);
        BankAccount to = account();
        to.freeze();

        from.transferTo(to, 400);

        assertEquals(600L, from.balanceCents());
        assertEquals(400L, to.balanceCents());
    }

    @Test
    void transferInsufficientFundsIsAtomic() {
        BankAccount from = accountWithBalance(0, 1_000);
        BankAccount to = account();

        assertThrows(BankAccount.InsufficientFundsException.class, () -> from.transferTo(to, 2_000));

        assertEquals(1_000L, from.balanceCents());
        assertEquals(0L, to.balanceCents());
        assertTrue(to.history().isEmpty());
    }

    @Test
    void transferOverDailyLimitIsAtomic() {
        BankAccount from = accountWithBalance(0, 100_000);
        BankAccount to = account();

        assertThrows(IllegalStateException.class,
                () -> from.transferTo(to, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));

        assertEquals(100_000L, from.balanceCents());
        assertEquals(0L, to.balanceCents());
        assertTrue(to.history().isEmpty());
    }

    @Test
    void transfersCountTowardSenderDailyLimit() {
        BankAccount from = accountWithBalance(0, 100_000);
        BankAccount to = account();

        from.transferTo(to, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertEquals(0L, from.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> from.withdraw(1));
        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 1));
    }

    @Test
    void incomingTransfersDoNotCountTowardReceiverDailyLimit() {
        BankAccount sender = accountWithBalance(0, 100_000);
        BankAccount receiver = account();

        sender.transferTo(receiver, 100_000);
        receiver.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertEquals(50_000L, receiver.balanceCents());
        assertEquals(0L, receiver.remainingDailyLimitCents());
    }

    // ---------- monthly fee ----------

    @Test
    void monthlyFeeChargedWhenBalanceBelowMinimum() {
        BankAccount a = accountWithBalance(0, 50_000);

        a.applyMonthlyFee();

        assertEquals(50_000L - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
        List<BankAccount.Transaction> h = a.history();
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.FEE,
                BankAccount.MONTHLY_FEE_CENTS, 49_500), h.get(h.size() - 1));
    }

    @Test
    void monthlyFeeChargedWhenJustBelowMinimum() {
        BankAccount a = accountWithBalance(0, BankAccount.MINIMUM_BALANCE_CENTS - 1);

        a.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS,
                a.balanceCents());
    }

    @Test
    void monthlyFeeNotChargedAtExactMinimum() {
        BankAccount a = accountWithBalance(0, BankAccount.MINIMUM_BALANCE_CENTS);

        a.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, a.balanceCents());
        assertEquals(1, a.history().size());
    }

    @Test
    void monthlyFeeNotChargedAboveMinimum() {
        BankAccount a = accountWithBalance(0, 150_000);

        a.applyMonthlyFee();

        assertEquals(150_000L, a.balanceCents());
    }

    @Test
    void monthlyFeeCanPushBalanceBelowOverdraftLimit() {
        BankAccount a = account(0);

        a.applyMonthlyFee();

        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
    }

    @Test
    void monthlyFeeIsChargedWhenFrozen() {
        BankAccount a = account(0);
        a.freeze();

        a.applyMonthlyFee();

        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
    }

    @Test
    void monthlyFeeIsIgnoredWhenClosed() {
        BankAccount a = account(0);
        a.close();

        a.applyMonthlyFee();

        assertEquals(0L, a.balanceCents());
        assertTrue(a.history().isEmpty());
    }

    @Test
    void monthlyFeeDoesNotCountTowardDailyLimit() {
        BankAccount a = accountWithBalance(0, 60_000);
        a.applyMonthlyFee();
        assertEquals(59_500L, a.balanceCents());

        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertEquals(9_500L, a.balanceCents());
        assertEquals(0L, a.remainingDailyLimitCents());
    }

    // ---------- status changes ----------

    @Test
    void freezeMovesActiveAccountToFrozen() {
        BankAccount a = account();

        a.freeze();

        assertEquals(BankAccount.Status.FROZEN, a.status());
    }

    @Test
    void freezeRejectsFrozenAccount() {
        BankAccount a = account();
        a.freeze();

        assertThrows(IllegalStateException.class, a::freeze);
    }

    @Test
    void freezeRejectsClosedAccount() {
        BankAccount a = account();
        a.close();

        assertThrows(IllegalStateException.class, a::freeze);
    }

    @Test
    void unfreezeMovesFrozenAccountToActive() {
        BankAccount a = account();
        a.freeze();

        a.unfreeze();

        assertEquals(BankAccount.Status.ACTIVE, a.status());
    }

    @Test
    void unfreezeRejectsActiveAccount() {
        BankAccount a = account();

        assertThrows(IllegalStateException.class, a::unfreeze);
    }

    @Test
    void closeEmptyActiveAccount() {
        BankAccount a = account();

        a.close();

        assertEquals(BankAccount.Status.CLOSED, a.status());
    }

    @Test
    void closeEmptyFrozenAccount() {
        BankAccount a = account();
        a.freeze();

        a.close();

        assertEquals(BankAccount.Status.CLOSED, a.status());
    }

    @Test
    void closeRejectedWhenBalancePositive() {
        BankAccount a = accountWithBalance(0, 100);

        assertThrows(IllegalStateException.class, a::close);
        assertEquals(BankAccount.Status.ACTIVE, a.status());
    }

    @Test
    void closeRejectedWhenBalanceNegative() {
        BankAccount a = accountWithBalance(1_000, 100);
        a.withdraw(500);
        assertEquals(-400L, a.balanceCents());

        assertThrows(IllegalStateException.class, a::close);
        assertEquals(BankAccount.Status.ACTIVE, a.status());
    }

    @Test
    void closeRejectedWhenAlreadyClosed() {
        BankAccount a = account();
        a.close();

        assertThrows(IllegalStateException.class, a::close);
    }

    @Test
    void closedAccountCannotBeUnfrozen() {
        BankAccount a = account();
        a.close();

        assertThrows(IllegalStateException.class, a::unfreeze);
        assertEquals(BankAccount.Status.CLOSED, a.status());
    }

    @Test
    void closedAccountCannotReceiveTransfer() {
        BankAccount from = accountWithBalance(0, 500);
        BankAccount to = account();
        to.close();

        assertThrows(IllegalStateException.class, () -> from.transferTo(to, 100));
        assertEquals(500L, from.balanceCents());
    }

    // ---------- history ----------

    @Test
    void historyRecordsChangesOldestFirst() {
        BankAccount a = account(0);
        a.deposit(2_000);
        a.withdraw(500);
        a.applyMonthlyFee();

        List<BankAccount.Transaction> h = a.history();

        assertEquals(3, h.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, h.get(1).type());
        assertEquals(BankAccount.TransactionType.FEE, h.get(2).type());
        assertEquals(1_500L - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
    }

    @Test
    void historyIsUnmodifiable() {
        BankAccount a = accountWithBalance(0, 100);

        assertThrows(UnsupportedOperationException.class,
                () -> a.history().add(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT, 1, 1)));
        assertFalse(a.history().isEmpty());
        assertEquals(1, a.history().size());
    }
}
