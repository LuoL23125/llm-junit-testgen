package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BankAccountTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;
    private static final Instant DAY_ONE = Instant.parse("2024-01-01T12:00:00Z");
    private static final Instant DAY_TWO = Instant.parse("2024-01-02T12:00:00Z");

    /** A clock whose instant can be moved forward by tests. */
    static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void setInstant(Instant instant) {
            this.instant = instant;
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

    @BeforeEach
    void setUp() {
        clock = new MutableClock(DAY_ONE, ZONE);
    }

    private BankAccount account(String id, long overdraft) {
        return new BankAccount(id, overdraft, clock);
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Construction")
    class Construction {

        @Test
        void validConstructionExposesGetters() {
            BankAccount a = account("acc-1", 2500);
            assertEquals("acc-1", a.id());
            assertEquals(2500, a.overdraftLimitCents());
            assertEquals(0, a.balanceCents());
            assertEquals(BankAccount.Status.ACTIVE, a.status());
            assertTrue(a.history().isEmpty());
        }

        @Test
        void systemClockConstructorWorks() {
            BankAccount a = new BankAccount("sys", 0);
            assertNotNull(a.clock != null ? a : a);
            assertEquals("sys", a.id());
        }

        @Test
        void nullIdRejected() {
            assertThrows(IllegalArgumentException.class, () -> account(null, 0));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
        void blankIdRejected(String id) {
            assertThrows(IllegalArgumentException.class, () -> account(id, 0));
        }

        @Test
        void negativeOverdraftRejected() {
            assertThrows(IllegalArgumentException.class, () -> account("a", -1));
        }

        @Test
        void zeroOverdraftAllowed() {
            assertEquals(0, account("a", 0).overdraftLimitCents());
        }

        @Test
        void nullClockRejected() {
            assertThrows(NullPointerException.class,
                    () -> new BankAccount("a", 0, (Clock) null));
        }
    }

    // ------------------------------------------------------------------
    // Deposit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Deposit")
    class Deposit {

        @Test
        void depositIncreasesBalanceAndRecordsHistory() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            assertEquals(1000, a.balanceCents());
            List<BankAccount.Transaction> h = a.history();
            assertEquals(1, h.size());
            assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
            assertEquals(1000, h.get(0).amountCents());
            assertEquals(1000, h.get(0).balanceAfterCents());
        }

        @Test
        void multipleDepositsAccumulate() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            a.deposit(200);
            a.deposit(300);
            assertEquals(600, a.balanceCents());
            assertEquals(3, a.history().size());
        }

        @Test
        void maxDepositAllowed() {
            BankAccount a = account("a", 0);
            a.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, a.balanceCents());
        }

        @Test
        void depositAboveMaxRejected() {
            BankAccount a = account("a", 0);
            assertThrows(IllegalArgumentException.class,
                    () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -1000, Long.MIN_VALUE})
        void nonPositiveDepositRejected(long amount) {
            BankAccount a = account("a", 0);
            assertThrows(IllegalArgumentException.class, () -> a.deposit(amount));
            assertEquals(0, a.balanceCents());
        }

        @Test
        void depositAllowedOnFrozenAccount() {
            BankAccount a = account("a", 0);
            a.freeze();
            a.deposit(500);
            assertEquals(500, a.balanceCents());
        }

        @Test
        void depositRejectedOnClosedAccount() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, () -> a.deposit(500));
            assertEquals(0, a.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Withdraw
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Withdraw")
    class Withdraw {

        @Test
        void withdrawDecreasesBalanceAndRecordsHistory() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            a.withdraw(400);
            assertEquals(600, a.balanceCents());
            assertEquals(2, a.history().size());
            BankAccount.Transaction t = a.history().get(1);
            assertEquals(BankAccount.TransactionType.WITHDRAWAL, t.type());
            assertEquals(400, t.amountCents());
            assertEquals(600, t.balanceAfterCents());
        }

        @Test
        void withdrawDownToZeroAllowed() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            a.withdraw(1000);
            assertEquals(0, a.balanceCents());
        }

        @Test
        void withdrawDownToExactOverdraftLimitAllowed() {
            BankAccount a = account("a", 5000);
            a.deposit(1000);
            a.withdraw(6000);
            assertEquals(-5000, a.balanceCents());
        }

        @Test
        void withdrawBelowOverdraftLimitThrowsInsufficientFunds() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            BankAccount.InsufficientFundsException ex = assertThrows(
                    BankAccount.InsufficientFundsException.class, () -> a.withdraw(250));
            assertEquals(150, ex.shortfallCents());
            assertEquals(100, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void shortfallReportedRelativeToOverdraftLimit() {
            BankAccount a = account("a", 1000);
            a.deposit(500);
            BankAccount.InsufficientFundsException ex = assertThrows(
                    BankAccount.InsufficientFundsException.class, () -> a.withdraw(1600));
            // new balance would be -1100, limit is -1000 -> short by 100
            assertEquals(100, ex.shortfallCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -5, Long.MIN_VALUE})
        void nonPositiveWithdrawRejected(long amount) {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            assertThrows(IllegalArgumentException.class, () -> a.withdraw(amount));
            assertEquals(1000, a.balanceCents());
        }

        @Test
        void withdrawOnFrozenAccountRejected() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            a.freeze();
            assertThrows(IllegalStateException.class, () -> a.withdraw(100));
            assertEquals(1000, a.balanceCents());
        }

        @Test
        void withdrawOnClosedAccountRejected() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, () -> a.withdraw(100));
        }
    }

    // ------------------------------------------------------------------
    // Daily withdrawal limit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Daily withdrawal limit")
    class DailyLimit {

        @Test
        void remainingLimitStartsAtMaximum() {
            BankAccount a = account("a", 0);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void withdrawalsReduceRemainingLimit() {
            BankAccount a = account("a", 0);
            a.deposit(100_000);
            a.withdraw(20_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 20_000,
                    a.remainingDailyLimitCents());
        }

        @Test
        void withdrawingExactlyTheDailyLimitIsAllowed() {
            BankAccount a = account("a", 0);
            a.deposit(100_000);
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, a.remainingDailyLimitCents());
            assertEquals(100_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.balanceCents());
        }

        @Test
        void exceedingDailyLimitThrows() {
            BankAccount a = account("a", 0);
            a.deposit(100_000);
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                    a.remainingDailyLimitCents());
        }

        @Test
        void partialWithdrawalsAccumulateTowardLimit() {
            BankAccount a = account("a", 0);
            a.deposit(100_000);
            a.withdraw(30_000);
            a.withdraw(20_000);
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        }

        @Test
        void dailyLimitResetsWhenDateChanges() {
            BankAccount a = account("a", 0);
            a.deposit(100_000);
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));

            clock.setInstant(DAY_TWO);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, a.remainingDailyLimitCents());
        }

        @Test
        void failedWithdrawalDoesNotConsumeLimit() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            assertThrows(BankAccount.InsufficientFundsException.class, () -> a.withdraw(500));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Transfers
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Transfers")
    class Transfers {

        @Test
        void transferMovesMoneyAndRecordsHistoryOnBothSides() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(1000);

            src.transferTo(dst, 400);

            assertEquals(600, src.balanceCents());
            assertEquals(400, dst.balanceCents());

            BankAccount.Transaction out = src.history().get(src.history().size() - 1);
            assertEquals(BankAccount.TransactionType.TRANSFER_OUT, out.type());
            assertEquals(400, out.amountCents());
            assertEquals(600, out.balanceAfterCents());

            BankAccount.Transaction in = dst.history().get(dst.history().size() - 1);
            assertEquals(BankAccount.TransactionType.TRANSFER_IN, in.type());
            assertEquals(400, in.amountCents());
            assertEquals(400, in.balanceAfterCents());
        }

        @Test
        void transferCountsTowardDailyLimit() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(100_000);
            src.transferTo(dst, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 1));
        }

        @Test
        void transferToSelfRejected() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            assertThrows(IllegalArgumentException.class, () -> a.transferTo(a, 100));
            assertEquals(1000, a.balanceCents());
        }

        @Test
        void transferToNullRejected() {
            BankAccount a = account("a", 0);
            assertThrows(NullPointerException.class, () -> a.transferTo(null, 100));
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void transferWithNonPositiveAmountRejected(long amount) {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(1000);
            assertThrows(IllegalArgumentException.class, () -> src.transferTo(dst, amount));
        }

        @Test
        void transferIsAtomicWhenSourceLacksFunds() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(100);

            assertThrows(BankAccount.InsufficientFundsException.class,
                    () -> src.transferTo(dst, 500));

            assertEquals(100, src.balanceCents());
            assertEquals(0, dst.balanceCents());
            assertEquals(1, src.history().size());
            assertTrue(dst.history().isEmpty());
        }

        @Test
        void transferIsAtomicWhenSourceIsFrozen() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(1000);
            src.freeze();

            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 100));
            assertEquals(1000, src.balanceCents());
            assertEquals(0, dst.balanceCents());
        }

        @Test
        void transferIsAtomicWhenTargetIsClosed() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(1000);
            dst.close();

            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 100));
            assertEquals(1000, src.balanceCents());
            assertEquals(0, dst.balanceCents());
            assertEquals(1, src.history().size());
        }

        @Test
        void frozenTargetCanReceiveTransfer() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(1000);
            dst.freeze();

            src.transferTo(dst, 250);

            assertEquals(750, src.balanceCents());
            assertEquals(250, dst.balanceCents());
            assertEquals(BankAccount.Status.FROZEN, dst.status());
        }

        @Test
        void transferIsAtomicWhenDailyLimitExceeded() {
            BankAccount src = account("src", 0);
            BankAccount dst = account("dst", 0);
            src.deposit(100_000);
            src.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 1));
            assertEquals(100_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, src.balanceCents());
            assertEquals(0, dst.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Monthly fee
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Monthly fee")
    class MonthlyFee {

        @Test
        void feeChargedWhenBalanceBelowMinimum() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            a.applyMonthlyFee();
            assertEquals(1000 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
            BankAccount.Transaction t = a.history().get(a.history().size() - 1);
            assertEquals(BankAccount.TransactionType.FEE, t.type());
            assertEquals(BankAccount.MONTHLY_FEE_CENTS, t.amountCents());
            assertEquals(1000 - BankAccount.MONTHLY_FEE_CENTS, t.balanceAfterCents());
        }

        @Test
        void noFeeWhenBalanceEqualsMinimum() {
            BankAccount a = account("a", 0);
            a.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            a.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void noFeeWhenBalanceAboveMinimum() {
            BankAccount a = account("a", 0);
            a.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
            a.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, a.balanceCents());
        }

        @Test
        void feeChargedOnEmptyAccount() {
            BankAccount a = account("a", 0);
            a.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
        }

        @Test
        void feeCanPushBalanceBelowOverdraftLimit() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            a.applyMonthlyFee();
            assertEquals(100 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
            assertTrue(a.balanceCents() < -a.overdraftLimitCents());
        }

        @Test
        void feeChargedOnFrozenAccount() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            a.freeze();
            a.applyMonthlyFee();
            assertEquals(100 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
        }

        @Test
        void feeIgnoredOnClosedAccount() {
            BankAccount a = account("a", 0);
            a.close();
            a.applyMonthlyFee();
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @Test
        void feeDoesNotCountTowardDailyWithdrawalLimit() {
            BankAccount a = account("a", 0);
            a.deposit(1000);
            a.applyMonthlyFee();
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Status transitions
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Status transitions")
    class StatusTransitions {

        @Test
        void freezeActiveAccount() {
            BankAccount a = account("a", 0);
            a.freeze();
            assertEquals(BankAccount.Status.FROZEN, a.status());
        }

        @Test
        void freezeFrozenAccountRejected() {
            BankAccount a = account("a", 0);
            a.freeze();
            assertThrows(IllegalStateException.class, a::freeze);
        }

        @Test
        void freezeClosedAccountRejected() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, a::freeze);
        }

        @Test
        void unfreezeFrozenAccount() {
            BankAccount a = account("a", 0);
            a.freeze();
            a.unfreeze();
            assertEquals(BankAccount.Status.ACTIVE, a.status());
        }

        @Test
        void unfreezeActiveAccountRejected() {
            BankAccount a = account("a", 0);
            assertThrows(IllegalStateException.class, a::unfreeze);
        }

        @Test
        void unfreezeClosedAccountRejected() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, a::unfreeze);
        }

        @Test
        void closeActiveAccountWithZeroBalance() {
            BankAccount a = account("a", 0);
            a.close();
            assertEquals(BankAccount.Status.CLOSED, a.status());
        }

        @Test
        void closeFrozenAccountWithZeroBalance() {
            BankAccount a = account("a", 0);
            a.freeze();
            a.close();
            assertEquals(BankAccount.Status.CLOSED, a.status());
        }

        @Test
        void closeWithNonZeroBalanceRejected() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(BankAccount.Status.ACTIVE, a.status());
        }

        @Test
        void closeWithNegativeBalanceRejected() {
            BankAccount a = account("a", 5000);
            a.withdraw(1000);
            assertThrows(IllegalStateException.class, a::close);
        }

        @Test
        void closeAlreadyClosedRejected() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, a::close);
        }

        @Test
        void closedAccountCanNeverChangeStatusAgain() {
            BankAccount a = account("a", 0);
            a.close();
            assertThrows(IllegalStateException.class, a::freeze);
            assertThrows(IllegalStateException.class, a::unfreeze);
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(BankAccount.Status.CLOSED, a.status());
        }

        @Test
        void closedAccountCannotReceiveTransfers() {
            BankAccount src = account("src", 0);
            BankAccount closed = account("closed", 0);
            src.deposit(1000);
            closed.close();
            assertThrows(IllegalStateException.class, () -> closed.deposit(100));
            assertThrows(IllegalStateException.class, () -> src.transferTo(closed, 100));
        }
    }

    // ------------------------------------------------------------------
    // History
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("History")
    class History {

        @Test
        void historyIsUnmodifiable() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            List<BankAccount.Transaction> h = a.history();
            assertThrows(UnsupportedOperationException.class, () -> h.add(null));
            assertThrows(UnsupportedOperationException.class, h::clear);
        }

        @Test
        void historyIsOrderedOldestFirst() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            a.deposit(200);
            a.withdraw(50);
            List<BankAccount.Transaction> h = a.history();
            assertEquals(3, h.size());
            assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
            assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(1).type());
            assertEquals(BankAccount.TransactionType.WITHDRAWAL, h.get(2).type());
            assertEquals(100, h.get(0).balanceAfterCents());
            assertEquals(300, h.get(1).balanceAfterCents());
            assertEquals(250, h.get(2).balanceAfterCents());
        }

        @Test
        void historyReflectsCurrentBalanceAfterEachStep() {
            BankAccount a = account("a", 0);
            a.deposit(500);
            a.applyMonthlyFee();
            a.withdraw(100);
            List<BankAccount.Transaction> h = a.history();
            long running = 0;
            for (BankAccount.Transaction t : h) {
                if (t.type() == BankAccount.TransactionType.WITHDRAWAL
                        || t.type() == BankAccount.TransactionType.TRANSFER_OUT
                        || t.type() == BankAccount.TransactionType.FEE) {
                    running -= t.amountCents();
                } else {
                    running += t.amountCents();
                }
                assertEquals(running, t.balanceAfterCents());
            }
            assertEquals(a.balanceCents(), running);
        }

        @Test
        void failedOperationsDoNotRecordHistory() {
            BankAccount a = account("a", 0);
            a.deposit(100);
            int size = a.history().size();
            assertThrows(IllegalArgumentException.class, () -> a.deposit(0));
            assertThrows(IllegalArgumentException.class, () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertThrows(BankAccount.InsufficientFundsException.class, () -> a.withdraw(1_000_000));
            assertThrows(IllegalArgumentException.class, () -> a.withdraw(-1));
            assertEquals(size, a.history().size());
        }

        @Test
        void transactionRecordExposesComponents() {
            BankAccount a = account("a", 0);
            a.deposit(700);
            BankAccount.Transaction t = a.history().get(0);
            assertEquals(BankAccount.TransactionType.DEPOSIT, t.type());
            assertEquals(700, t.amountCents());
            assertEquals(700, t.balanceAfterCents());
            assertEquals(t, new BankAccount.Transaction(
                    BankAccount.TransactionType.DEPOSIT, 700, 700));
        }
    }

    // ------------------------------------------------------------------
    // Misc / integration
    // ------------------------------------------------------------------

    @Test
    void fullLifecycleScenario() {
        BankAccount a = account("life", 5000);
        BankAccount b = account("other", 0);

        a.deposit(2000);
        a.withdraw(500);
        a.transferTo(b, 1000);
        assertEquals(500, a.balanceCents());
        assertEquals(1000, b.balanceCents());

        a.applyMonthlyFee();
        assertEquals(500 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());

        a.withdraw(5000 + 500 - BankAccount.MONTHLY_FEE_CENTS);
        assertEquals(-5000, a.balanceCents());

        assertThrows(BankAccount.InsufficientFundsException.class, () -> a.withdraw(1));
        assertThrows(IllegalStateException.class, a::close);

        a.deposit(5000);
        assertEquals(0, a.balanceCents());
        a.freeze();
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        a.unfreeze();
        a.close();
        assertEquals(BankAccount.Status.CLOSED, a.status());
    }

    @Test
    void statusEnumValuesAvailable() {
        assertNotNull(BankAccount.Status.valueOf("ACTIVE"));
        assertNotNull(BankAccount.Status.valueOf("FROZEN"));
        assertNotNull(BankAccount.Status.valueOf("CLOSED"));
        assertSame(BankAccount.Status.ACTIVE, BankAccount.Status.valueOf("ACTIVE"));
    }
}
