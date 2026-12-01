package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.neu.testgen.BankAccount.InsufficientFundsException;
import edu.neu.testgen.BankAccount.Status;
import edu.neu.testgen.BankAccount.Transaction;
import edu.neu.testgen.BankAccount.TransactionType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    /** A clock whose time can be moved forward by tests. */
    static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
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

    private static final Instant START = Instant.parse("2024-03-15T10:00:00Z");

    private MutableClock clock;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(START, ZoneOffset.UTC);
    }

    private BankAccount account(String id, long overdraft) {
        return new BankAccount(id, overdraft, clock);
    }

    private BankAccount account(long overdraft) {
        return account("ACC-1", overdraft);
    }

    // ------------------------------------------------------------------
    // Constructor
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        void newAccountHasExpectedInitialState() {
            BankAccount a = account("ABC", 2_500);
            assertEquals("ABC", a.id());
            assertEquals(2_500, a.overdraftLimitCents());
            assertEquals(0, a.balanceCents());
            assertEquals(Status.ACTIVE, a.status());
            assertTrue(a.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void zeroOverdraftLimitIsAllowed() {
            BankAccount a = account(0);
            assertEquals(0, a.overdraftLimitCents());
        }

        @Test
        void twoArgConstructorUsesSystemClockAndWorks() {
            BankAccount a = new BankAccount("SYS", 100);
            assertEquals("SYS", a.id());
            assertEquals(100, a.overdraftLimitCents());
            assertEquals(Status.ACTIVE, a.status());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
            a.deposit(1_000);
            a.withdraw(400);
            assertEquals(600, a.balanceCents());
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "   ", "\t", "\n"})
        void nullOrBlankIdIsRejected(String id) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
        }

        @ParameterizedTest
        @NullAndEmptySource
        @ValueSource(strings = {" ", "\t"})
        void nullOrBlankIdIsRejectedWithSystemClockConstructor(String id) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0));
        }

        @ParameterizedTest
        @ValueSource(longs = {-1, -100, Long.MIN_VALUE})
        void negativeOverdraftLimitIsRejected(long limit) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("X", limit, clock));
        }

        @Test
        void nullClockIsRejectedWithNpe() {
            assertThrows(NullPointerException.class, () -> new BankAccount("X", 0, null));
        }
    }

    // ------------------------------------------------------------------
    // Deposit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Deposit")
    class DepositTests {

        @Test
        void depositIncreasesBalanceAndRecordsHistory() {
            BankAccount a = account(0);
            a.deposit(1_234);
            assertEquals(1_234, a.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.DEPOSIT, 1_234, 1_234)), a.history());
        }

        @Test
        void multipleDepositsAccumulate() {
            BankAccount a = account(0);
            a.deposit(100);
            a.deposit(250);
            assertEquals(350, a.balanceCents());
            assertEquals(2, a.history().size());
            assertEquals(new Transaction(TransactionType.DEPOSIT, 250, 350), a.history().get(1));
        }

        @Test
        void depositOfOneCentIsAllowed() {
            BankAccount a = account(0);
            a.deposit(1);
            assertEquals(1, a.balanceCents());
        }

        @Test
        void depositOfExactlyMaxIsAllowed() {
            BankAccount a = account(0);
            a.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, a.balanceCents());
        }

        @Test
        void depositAboveMaxIsRejectedAndNothingChanges() {
            BankAccount a = account(0);
            assertThrows(IllegalArgumentException.class,
                    () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -500, Long.MIN_VALUE})
        void nonPositiveDepositIsRejected(long cents) {
            BankAccount a = account(0);
            assertThrows(IllegalArgumentException.class, () -> a.deposit(cents));
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @Test
        void depositIntoFrozenAccountIsAllowed() {
            BankAccount a = account(0);
            a.freeze();
            a.deposit(500);
            assertEquals(500, a.balanceCents());
            assertEquals(Status.FROZEN, a.status());
        }

        @Test
        void depositIntoClosedAccountIsRejected() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalStateException.class, () -> a.deposit(500));
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @Test
        void invalidAmountOnClosedAccountThrowsIllegalArgumentFirst() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalArgumentException.class, () -> a.deposit(0));
        }

        @Test
        void depositDoesNotAffectDailyLimit() {
            BankAccount a = account(0);
            a.deposit(10_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void depositIntoOverdrawnAccount() {
            BankAccount a = account(1_000);
            a.withdraw(800);
            a.deposit(300);
            assertEquals(-500, a.balanceCents());
            assertEquals(new Transaction(TransactionType.DEPOSIT, 300, -500), a.history().get(1));
        }
    }

    // ------------------------------------------------------------------
    // Withdraw
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Withdraw")
    class WithdrawTests {

        @Test
        void withdrawDecreasesBalanceAndRecordsHistory() {
            BankAccount a = account(0);
            a.deposit(10_000);
            a.withdraw(3_000);
            assertEquals(7_000, a.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 3_000, 7_000), a.history().get(1));
        }

        @Test
        void withdrawEntireBalanceWithNoOverdraft() {
            BankAccount a = account(0);
            a.deposit(2_000);
            a.withdraw(2_000);
            assertEquals(0, a.balanceCents());
        }

        @Test
        void withdrawDownToExactlyOverdraftLimit() {
            BankAccount a = account(5_000);
            a.withdraw(5_000);
            assertEquals(-5_000, a.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 5_000, -5_000), a.history().get(0));
        }

        @Test
        void withdrawOneCentBelowOverdraftLimitThrows() {
            BankAccount a = account(5_000);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> a.withdraw(5_001));
            assertEquals(1, ex.shortfallCents());
            assertEquals("insufficient funds, short by 1 cents", ex.getMessage());
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
        }

        @Test
        void insufficientFundsShortfallWithZeroOverdraft() {
            BankAccount a = account(0);
            a.deposit(1_000);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> a.withdraw(1_500));
            assertEquals(500, ex.shortfallCents());
            assertEquals(1_000, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void insufficientFundsIsARuntimeException() {
            BankAccount a = account(0);
            RuntimeException ex = assertThrows(RuntimeException.class, () -> a.withdraw(1));
            assertTrue(ex instanceof InsufficientFundsException);
        }

        @Test
        void failedWithdrawalDoesNotConsumeDailyLimit() {
            BankAccount a = account(0);
            assertThrows(InsufficientFundsException.class, () -> a.withdraw(10_000));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void nonPositiveWithdrawalIsRejected(long cents) {
            BankAccount a = account(1_000);
            a.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> a.withdraw(cents));
            assertEquals(1_000, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void withdrawFromFrozenAccountIsRejected() {
            BankAccount a = account(0);
            a.deposit(1_000);
            a.freeze();
            assertThrows(IllegalStateException.class, () -> a.withdraw(100));
            assertEquals(1_000, a.balanceCents());
        }

        @Test
        void withdrawFromClosedAccountIsRejected() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalStateException.class, () -> a.withdraw(100));
        }

        @Test
        void withdrawAfterUnfreezeWorks() {
            BankAccount a = account(0);
            a.deposit(1_000);
            a.freeze();
            a.unfreeze();
            a.withdraw(400);
            assertEquals(600, a.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Daily limit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Daily withdrawal limit")
    class DailyLimitTests {

        @Test
        void remainingLimitDecreasesWithWithdrawals() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(12_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 12_000, a.remainingDailyLimitCents());
        }

        @Test
        void withdrawExactlyDailyLimitIsAllowed() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, a.remainingDailyLimitCents());
            assertEquals(50_000, a.balanceCents());
        }

        @Test
        void multipleWithdrawalsUpToLimitThenOneMoreCentFails() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(20_000);
            a.withdraw(30_000);
            assertEquals(0, a.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));
            assertEquals(50_000, a.balanceCents());
            assertEquals(3, a.history().size());
        }

        @Test
        void singleWithdrawalAboveLimitIsRejected() {
            BankAccount a = account(0);
            a.deposit(100_000);
            assertThrows(IllegalStateException.class,
                    () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(100_000, a.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void dailyLimitIsCheckedBeforeFunds() {
            BankAccount a = account(0);
            assertThrows(IllegalStateException.class,
                    () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        }

        @Test
        void limitDoesNotResetLaterOnSameDay() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(50_000);
            clock.advance(Duration.ofHours(13)); // 23:00 same day
            assertEquals(0, a.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        }

        @Test
        void limitResetsWhenDateChanges() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(50_000);
            clock.advance(Duration.ofHours(14)); // 00:00 next day
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
            a.withdraw(50_000);
            assertEquals(0, a.balanceCents());
            assertEquals(0, a.remainingDailyLimitCents());
        }

        @Test
        void limitResetsAfterSeveralDays() {
            BankAccount a = account(0);
            a.deposit(100_000);
            a.withdraw(30_000);
            clock.advance(Duration.ofDays(3));
            a.withdraw(50_000);
            assertEquals(20_000, a.balanceCents());
        }

        @Test
        void transfersCountTowardsDailyLimit() {
            BankAccount a = account("A", 0);
            BankAccount b = account("B", 0);
            a.deposit(100_000);
            a.transferTo(b, 30_000);
            assertEquals(20_000, a.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> a.withdraw(20_001));
            a.withdraw(20_000);
            assertEquals(0, a.remainingDailyLimitCents());
        }

        @Test
        void receivingTransferDoesNotAffectReceiverDailyLimit() {
            BankAccount a = account("A", 0);
            BankAccount b = account("B", 0);
            a.deposit(10_000);
            a.transferTo(b, 5_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, b.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Transfer
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Transfer")
    class TransferTests {

        private BankAccount source;
        private BankAccount target;

        @BeforeEach
        void init() {
            source = account("SRC", 1_000);
            target = account("DST", 0);
        }

        @Test
        void transferMovesMoneyAndRecordsBothSides() {
            source.deposit(10_000);
            source.transferTo(target, 4_000);
            assertEquals(6_000, source.balanceCents());
            assertEquals(4_000, target.balanceCents());
            assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 4_000, 6_000), source.history().get(1));
            assertEquals(List.of(new Transaction(TransactionType.TRANSFER_IN, 4_000, 4_000)), target.history());
        }

        @Test
        void transferCanUseOverdraftDownToLimit() {
            source.transferTo(target, 1_000);
            assertEquals(-1_000, source.balanceCents());
            assertEquals(1_000, target.balanceCents());
        }

        @Test
        void transferToFrozenTargetIsAllowed() {
            source.deposit(5_000);
            target.freeze();
            source.transferTo(target, 2_000);
            assertEquals(3_000, source.balanceCents());
            assertEquals(2_000, target.balanceCents());
            assertEquals(Status.FROZEN, target.status());
        }

        @Test
        void nullTargetThrowsNpe() {
            assertThrows(NullPointerException.class, () -> source.transferTo(null, 100));
        }

        @Test
        void nullTargetWithInvalidAmountStillThrowsNpe() {
            assertThrows(NullPointerException.class, () -> source.transferTo(null, 0));
        }

        @Test
        void transferToSelfIsRejected() {
            source.deposit(5_000);
            assertThrows(IllegalArgumentException.class, () -> source.transferTo(source, 100));
            assertEquals(5_000, source.balanceCents());
            assertEquals(1, source.history().size());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void nonPositiveTransferIsRejected(long cents) {
            source.deposit(5_000);
            assertThrows(IllegalArgumentException.class, () -> source.transferTo(target, cents));
            assertEquals(5_000, source.balanceCents());
            assertEquals(0, target.balanceCents());
        }

        @Test
        void transferFromFrozenSourceIsRejectedAndNothingChanges() {
            source.deposit(5_000);
            source.freeze();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
            assertEquals(5_000, source.balanceCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void transferFromClosedSourceIsRejected() {
            source.close();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
            assertEquals(0, target.balanceCents());
        }

        @Test
        void transferToClosedTargetIsAtomic() {
            source.deposit(5_000);
            target.close();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 1_000));
            assertEquals(5_000, source.balanceCents());
            assertEquals(1, source.history().size());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, source.remainingDailyLimitCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
            assertEquals(Status.CLOSED, target.status());
        }

        @Test
        void insufficientFundsTransferIsAtomic() {
            source.deposit(500);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> source.transferTo(target, 2_000));
            assertEquals(500, ex.shortfallCents());
            assertEquals(500, source.balanceCents());
            assertEquals(1, source.history().size());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, source.remainingDailyLimitCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void overDailyLimitTransferIsAtomic() {
            source.deposit(100_000);
            source.withdraw(40_000);
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 10_001));
            assertEquals(60_000, source.balanceCents());
            assertEquals(10_000, source.remainingDailyLimitCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void transfersInBothDirections() {
            source.deposit(10_000);
            source.transferTo(target, 3_000);
            target.transferTo(source, 1_000);
            assertEquals(8_000, source.balanceCents());
            assertEquals(2_000, target.balanceCents());
            assertEquals(new Transaction(TransactionType.TRANSFER_IN, 1_000, 8_000), source.history().get(2));
            assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 1_000, 2_000), target.history().get(1));
        }
    }

    // ------------------------------------------------------------------
    // Monthly fee
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Monthly fee")
    class MonthlyFeeTests {

        @Test
        void feeChargedWhenBalanceBelowMinimum() {
            BankAccount a = account(0);
            a.deposit(10_000);
            a.applyMonthlyFee();
            assertEquals(10_000 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
            assertEquals(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS, 9_500),
                    a.history().get(1));
        }

        @Test
        void feeChargedOneCentBelowMinimum() {
            BankAccount a = account(0);
            a.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
            a.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
            assertEquals(2, a.history().size());
        }

        @Test
        void noFeeAtExactlyMinimum() {
            BankAccount a = account(0);
            a.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            a.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void noFeeAboveMinimum() {
            BankAccount a = account(0);
            a.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
            a.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, a.balanceCents());
            assertEquals(1, a.history().size());
        }

        @Test
        void feeOnZeroBalanceGoesBelowOverdraftLimit() {
            BankAccount a = account(0);
            a.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, a.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.FEE, 500, -500)), a.history());
        }

        @Test
        void feeChargedEvenWhenAtOverdraftLimit() {
            BankAccount a = account(1_000);
            a.withdraw(1_000);
            a.applyMonthlyFee();
            assertEquals(-1_500, a.balanceCents());
        }

        @Test
        void withdrawalFailsAfterFeePushesBelowOverdraftLimit() {
            BankAccount a = account(0);
            a.applyMonthlyFee();
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> a.withdraw(1));
            assertEquals(501, ex.shortfallCents());
        }

        @Test
        void feeAppliedRepeatedly() {
            BankAccount a = account(0);
            a.applyMonthlyFee();
            a.applyMonthlyFee();
            a.applyMonthlyFee();
            assertEquals(-1_500, a.balanceCents());
            assertEquals(3, a.history().size());
            assertEquals(new Transaction(TransactionType.FEE, 500, -1_500), a.history().get(2));
        }

        @Test
        void feeDoesNotCountTowardsDailyLimit() {
            BankAccount a = account(0);
            a.applyMonthlyFee();
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void feeChargedOnFrozenAccount() {
            BankAccount a = account(0);
            a.deposit(1_000);
            a.freeze();
            a.applyMonthlyFee();
            assertEquals(500, a.balanceCents());
            assertEquals(Status.FROZEN, a.status());
        }

        @Test
        void feeIgnoredOnClosedAccount() {
            BankAccount a = account(0);
            a.close();
            a.applyMonthlyFee();
            assertEquals(0, a.balanceCents());
            assertTrue(a.history().isEmpty());
            assertEquals(Status.CLOSED, a.status());
        }
    }

    // ------------------------------------------------------------------
    // Status transitions
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Status transitions")
    class StatusTests {

        @Test
        void freezeActiveAccount() {
            BankAccount a = account(0);
            a.freeze();
            assertEquals(Status.FROZEN, a.status());
        }

        @Test
        void freezeFrozenAccountThrows() {
            BankAccount a = account(0);
            a.freeze();
            assertThrows(IllegalStateException.class, a::freeze);
            assertEquals(Status.FROZEN, a.status());
        }

        @Test
        void freezeClosedAccountThrows() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalStateException.class, a::freeze);
            assertEquals(Status.CLOSED, a.status());
        }

        @Test
        void unfreezeFrozenAccount() {
            BankAccount a = account(0);
            a.freeze();
            a.unfreeze();
            assertEquals(Status.ACTIVE, a.status());
        }

        @Test
        void unfreezeActiveAccountThrows() {
            BankAccount a = account(0);
            assertThrows(IllegalStateException.class, a::unfreeze);
            assertEquals(Status.ACTIVE, a.status());
        }

        @Test
        void unfreezeClosedAccountThrows() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalStateException.class, a::unfreeze);
            assertEquals(Status.CLOSED, a.status());
        }

        @Test
        void closeActiveAccountWithZeroBalance() {
            BankAccount a = account(0);
            a.close();
            assertEquals(Status.CLOSED, a.status());
        }

        @Test
        void closeFrozenAccountWithZeroBalance() {
            BankAccount a = account(0);
            a.freeze();
            a.close();
            assertEquals(Status.CLOSED, a.status());
        }

        @Test
        void closeAfterBalanceReturnsToZero() {
            BankAccount a = account(0);
            a.deposit(1_000);
            a.withdraw(1_000);
            a.close();
            assertEquals(Status.CLOSED, a.status());
        }

        @Test
        void closeWithPositiveBalanceThrows() {
            BankAccount a = account(0);
            a.deposit(1);
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(Status.ACTIVE, a.status());
        }

        @Test
        void closeWithNegativeBalanceThrows() {
            BankAccount a = account(1_000);
            a.withdraw(500);
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(Status.ACTIVE, a.status());
        }

        @Test
        void closeFrozenAccountWithNonZeroBalanceThrows() {
            BankAccount a = account(0);
            a.deposit(100);
            a.freeze();
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(Status.FROZEN, a.status());
        }

        @Test
        void closeClosedAccountThrows() {
            BankAccount a = account(0);
            a.close();
            assertThrows(IllegalStateException.class, a::close);
            assertEquals(Status.CLOSED, a.status());
        }
    }

    // ------------------------------------------------------------------
    // History
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("History")
    class HistoryTests {

        @Test
        void historyIsUnmodifiable() {
            BankAccount a = account(0);
            a.deposit(100);
            List<Transaction> h = a.history();
            assertThrows(UnsupportedOperationException.class,
                    () -> h.add(new Transaction(TransactionType.DEPOSIT, 1, 1)));
            assertThrows(UnsupportedOperationException.class, h::clear);
            assertThrows(UnsupportedOperationException.class, () -> h.remove(0));
            assertEquals(1, a.history().size());
        }

        @Test
        void historyRecordsAllOperationsInOrder() {
            BankAccount a = account("A", 1_000);
            BankAccount b = account("B", 0);
            a.deposit(5_000);
            a.withdraw(1_000);
            a.transferTo(b, 2_000);
            b.transferTo(a, 500);
            a.applyMonthlyFee();

            List<Transaction> expected = List.of(
                    new Transaction(TransactionType.DEPOSIT, 5_000, 5_000),
                    new Transaction(TransactionType.WITHDRAWAL, 1_000, 4_000),
                    new Transaction(TransactionType.TRANSFER_OUT, 2_000, 2_000),
                    new Transaction(TransactionType.TRANSFER_IN, 500, 2_500),
                    new Transaction(TransactionType.FEE, 500, 2_000));
            assertEquals(expected, a.history());
            assertEquals(2_000, a.balanceCents());
        }

        @Test
        void failedOperationsAreNotRecorded() {
            BankAccount a = account(0);
            a.deposit(100);
            assertThrows(IllegalArgumentException.class, () -> a.deposit(0));
            assertThrows(IllegalArgumentException.class,
                    () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertThrows(InsufficientFundsException.class, () -> a.withdraw(200));
            assertEquals(1, a.history().size());
        }

        @Test
        void transactionRecordAccessors() {
            Transaction t = new Transaction(TransactionType.FEE, 500, -500);
            assertSame(TransactionType.FEE, t.type());
            assertEquals(500, t.amountCents());
            assertEquals(-500, t.balanceAfterCents());
        }

        @Test
        void insufficientFundsExceptionAccessors() {
            InsufficientFundsException ex = new InsufficientFundsException(42);
            assertEquals(42, ex.shortfallCents());
            assertEquals("insufficient funds, short by 42 cents", ex.getMessage());
        }
    }
}
