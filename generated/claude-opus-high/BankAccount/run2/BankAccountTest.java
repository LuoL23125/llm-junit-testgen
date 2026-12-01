package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    /** A controllable clock so tests can move across calendar days. */
    static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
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

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }
    }

    private static final Instant START = Instant.parse("2024-01-15T10:00:00Z");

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
    @Nested
    @DisplayName("Construction")
    class Construction {

        @Test
        void newAccountHasExpectedInitialState() {
            BankAccount acc = account("ABC", 2_500);
            assertAll(
                    () -> assertEquals("ABC", acc.id()),
                    () -> assertEquals(0, acc.balanceCents()),
                    () -> assertEquals(Status.ACTIVE, acc.status()),
                    () -> assertEquals(2_500, acc.overdraftLimitCents()),
                    () -> assertTrue(acc.history().isEmpty()),
                    () -> assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                            acc.remainingDailyLimitCents()));
        }

        @Test
        void zeroOverdraftLimitIsAllowed() {
            BankAccount acc = account(0);
            assertEquals(0, acc.overdraftLimitCents());
        }

        @Test
        void twoArgConstructorUsesSystemClockAndWorks() {
            BankAccount acc = new BankAccount("SYS", 0);
            acc.deposit(1_000);
            acc.withdraw(400);
            assertEquals(600, acc.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 400, acc.remainingDailyLimitCents());
        }

        @Test
        void nullIdThrows() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, clock));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
        void blankIdThrows(String id) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
        }

        @ParameterizedTest
        @ValueSource(longs = {-1, -100, Long.MIN_VALUE})
        void negativeOverdraftThrows(long limit) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("A", limit, clock));
        }

        @Test
        void nullClockThrowsNullPointer() {
            assertThrows(NullPointerException.class, () -> new BankAccount("A", 0, null));
        }

        @Test
        void twoArgConstructorValidatesToo() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(" ", 0));
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("A", -1));
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Deposit")
    class Deposit {

        @Test
        void depositIncreasesBalanceAndRecordsHistory() {
            BankAccount acc = account(0);
            acc.deposit(1_234);
            assertEquals(1_234, acc.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.DEPOSIT, 1_234, 1_234)), acc.history());
        }

        @Test
        void multipleDepositsAccumulate() {
            BankAccount acc = account(0);
            acc.deposit(100);
            acc.deposit(250);
            assertEquals(350, acc.balanceCents());
            assertEquals(2, acc.history().size());
            assertEquals(new Transaction(TransactionType.DEPOSIT, 250, 350), acc.history().get(1));
        }

        @Test
        void minimumDepositOfOneCent() {
            BankAccount acc = account(0);
            acc.deposit(1);
            assertEquals(1, acc.balanceCents());
        }

        @Test
        void depositExactlyMaxIsAllowed() {
            BankAccount acc = account(0);
            acc.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, acc.balanceCents());
        }

        @Test
        void depositAboveMaxThrowsAndChangesNothing() {
            BankAccount acc = account(0);
            assertThrows(IllegalArgumentException.class,
                    () -> acc.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertEquals(0, acc.balanceCents());
            assertTrue(acc.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -500, Long.MIN_VALUE})
        void nonPositiveDepositThrows(long cents) {
            BankAccount acc = account(0);
            assertThrows(IllegalArgumentException.class, () -> acc.deposit(cents));
            assertEquals(0, acc.balanceCents());
            assertTrue(acc.history().isEmpty());
        }

        @Test
        void depositIntoFrozenAccountIsAllowed() {
            BankAccount acc = account(0);
            acc.freeze();
            acc.deposit(700);
            assertEquals(700, acc.balanceCents());
            assertEquals(Status.FROZEN, acc.status());
        }

        @Test
        void depositIntoClosedAccountThrows() {
            BankAccount acc = account(0);
            acc.close();
            assertThrows(IllegalStateException.class, () -> acc.deposit(100));
            assertEquals(0, acc.balanceCents());
            assertTrue(acc.history().isEmpty());
        }

        @Test
        void invalidAmountCheckedBeforeClosedStatus() {
            BankAccount acc = account(0);
            acc.close();
            assertThrows(IllegalArgumentException.class, () -> acc.deposit(0));
        }

        @Test
        void depositDoesNotAffectDailyLimit() {
            BankAccount acc = account(0);
            acc.deposit(5_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Withdraw")
    class Withdraw {

        @Test
        void withdrawDecreasesBalanceAndRecordsHistory() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.withdraw(300);
            assertEquals(700, acc.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 300, 700), acc.history().get(1));
        }

        @Test
        void withdrawEntireBalanceWithNoOverdraft() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.withdraw(1_000);
            assertEquals(0, acc.balanceCents());
        }

        @Test
        void withdrawDownToExactlyNegativeOverdraftLimit() {
            BankAccount acc = account(1_000);
            acc.deposit(500);
            acc.withdraw(1_500);
            assertEquals(-1_000, acc.balanceCents());
        }

        @Test
        void withdrawOneCentBelowOverdraftLimitThrowsWithShortfall() {
            BankAccount acc = account(1_000);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> acc.withdraw(1_001));
            assertEquals(1, ex.shortfallCents());
            assertEquals("insufficient funds, short by 1 cents", ex.getMessage());
            assertEquals(0, acc.balanceCents());
            assertTrue(acc.history().isEmpty());
        }

        @Test
        void shortfallComputedCorrectlyWithPositiveBalance() {
            BankAccount acc = account(200);
            acc.deposit(300);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> acc.withdraw(1_000));
            // new balance would be -700, limit is -200 => short by 500
            assertEquals(500, ex.shortfallCents());
            assertEquals(300, acc.balanceCents());
        }

        @Test
        void insufficientFundsWithZeroOverdraft() {
            BankAccount acc = account(0);
            acc.deposit(100);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> acc.withdraw(101));
            assertEquals(1, ex.shortfallCents());
        }

        @Test
        void insufficientFundsIsRuntimeException() {
            assertTrue(RuntimeException.class.isAssignableFrom(InsufficientFundsException.class));
        }

        @Test
        void failedWithdrawalDoesNotConsumeDailyLimit() {
            BankAccount acc = account(0);
            assertThrows(InsufficientFundsException.class, () -> acc.withdraw(100));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void nonPositiveWithdrawalThrows(long cents) {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> acc.withdraw(cents));
            assertEquals(1_000, acc.balanceCents());
            assertEquals(1, acc.history().size());
        }

        @Test
        void withdrawFromFrozenAccountThrows() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.freeze();
            assertThrows(IllegalStateException.class, () -> acc.withdraw(100));
            assertEquals(1_000, acc.balanceCents());
        }

        @Test
        void withdrawFromClosedAccountThrows() {
            BankAccount acc = account(0);
            acc.close();
            assertThrows(IllegalStateException.class, () -> acc.withdraw(100));
        }

        @Test
        void withdrawAfterUnfreezeWorks() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.freeze();
            acc.unfreeze();
            acc.withdraw(400);
            assertEquals(600, acc.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Daily withdrawal limit")
    class DailyLimit {

        @Test
        void remainingLimitDecreasesWithWithdrawals() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(12_345);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 12_345, acc.remainingDailyLimitCents());
        }

        @Test
        void withdrawingExactlyTheDailyLimitIsAllowed() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, acc.remainingDailyLimitCents());
            assertEquals(100_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.balanceCents());
        }

        @Test
        void singleWithdrawalOverLimitThrows() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            assertThrows(IllegalStateException.class,
                    () -> acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(100_000, acc.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        }

        @Test
        void cumulativeWithdrawalsOverLimitThrow() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(30_000);
            acc.withdraw(20_000);
            assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
            assertEquals(50_000, acc.balanceCents());
            assertEquals(3, acc.history().size());
        }

        @Test
        void dailyLimitCheckedBeforeFunds() {
            BankAccount acc = account(0);
            // Both over the daily limit and insufficient funds: daily limit wins.
            assertThrows(IllegalStateException.class,
                    () -> acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        }

        @Test
        void overdraftUsableUpToDailyLimit() {
            BankAccount acc = account(100_000);
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(-BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.balanceCents());
        }

        @Test
        void transfersCountTowardsDailyLimit() {
            BankAccount src = account("SRC", 0);
            BankAccount dst = account("DST", 0);
            src.deposit(100_000);
            src.withdraw(30_000);
            src.transferTo(dst, 20_000);
            assertEquals(0, src.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> src.withdraw(1));
            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 1));
        }

        @Test
        void receivingTransferDoesNotAffectReceiversLimit() {
            BankAccount src = account("SRC", 0);
            BankAccount dst = account("DST", 0);
            src.deposit(10_000);
            src.transferTo(dst, 5_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, dst.remainingDailyLimitCents());
        }

        @Test
        void limitResetsOnNextDay() {
            BankAccount acc = account(0);
            acc.deposit(200_000);
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, acc.remainingDailyLimitCents());

            clock.advance(Duration.ofDays(1));

            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(200_000 - 2 * BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.balanceCents());
        }

        @Test
        void limitDoesNotResetLaterOnSameDay() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(40_000);
            clock.advance(Duration.ofHours(5)); // 15:00 same day
            assertEquals(10_000, acc.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> acc.withdraw(10_001));
        }

        @Test
        void limitResetsJustAfterMidnight() {
            clock = new MutableClock(Instant.parse("2024-01-15T23:59:00Z"), ZoneOffset.UTC);
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> acc.withdraw(1));

            clock.advance(Duration.ofMinutes(2)); // 00:01 next day

            assertDoesNotThrow(() -> acc.withdraw(1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1, acc.remainingDailyLimitCents());
        }

        @Test
        void limitResetsWhenClockMovesBackward() {
            BankAccount acc = account(0);
            acc.deposit(100_000);
            acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            clock.advance(Duration.ofDays(-1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Transfer")
    class Transfer {

        private BankAccount src;
        private BankAccount dst;

        @BeforeEach
        void init() {
            src = account("SRC", 0);
            dst = account("DST", 0);
        }

        @Test
        void transferMovesMoneyAndRecordsBothSides() {
            src.deposit(10_000);
            dst.deposit(1_000);
            src.transferTo(dst, 4_000);

            assertEquals(6_000, src.balanceCents());
            assertEquals(5_000, dst.balanceCents());
            assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 4_000, 6_000), src.history().get(1));
            assertEquals(new Transaction(TransactionType.TRANSFER_IN, 4_000, 5_000), dst.history().get(1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 4_000, src.remainingDailyLimitCents());
        }

        @Test
        void transferUsingOverdraft() {
            BankAccount od = account("OD", 1_000);
            od.transferTo(dst, 1_000);
            assertEquals(-1_000, od.balanceCents());
            assertEquals(1_000, dst.balanceCents());
        }

        @Test
        void transferToNullThrowsNullPointer() {
            src.deposit(1_000);
            assertThrows(NullPointerException.class, () -> src.transferTo(null, 100));
            assertEquals(1_000, src.balanceCents());
        }

        @Test
        void transferToSelfThrows() {
            src.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> src.transferTo(src, 100));
            assertEquals(1_000, src.balanceCents());
            assertEquals(1, src.history().size());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, Long.MIN_VALUE})
        void transferNonPositiveAmountThrows(long cents) {
            src.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> src.transferTo(dst, cents));
            assertEquals(1_000, src.balanceCents());
            assertEquals(0, dst.balanceCents());
        }

        @Test
        void transferAmountMayExceedMaxDeposit() {
            // MAX_DEPOSIT only applies to deposits; but daily limit is lower anyway.
            src.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertThrows(IllegalStateException.class,
                    () -> src.transferTo(dst, BankAccount.MAX_DEPOSIT_CENTS));
        }

        @Test
        void transferFromFrozenSourceThrows() {
            src.deposit(1_000);
            src.freeze();
            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 100));
            assertEquals(1_000, src.balanceCents());
            assertEquals(0, dst.balanceCents());
        }

        @Test
        void transferFromClosedSourceThrows() {
            src.close();
            dst.deposit(100);
            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 50));
            assertEquals(100, dst.balanceCents());
        }

        @Test
        void transferToFrozenTargetIsAllowed() {
            src.deposit(1_000);
            dst.freeze();
            src.transferTo(dst, 300);
            assertEquals(700, src.balanceCents());
            assertEquals(300, dst.balanceCents());
            assertEquals(Status.FROZEN, dst.status());
        }

        @Test
        void transferToClosedTargetIsAtomic() {
            src.deposit(1_000);
            dst.close();
            assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 300));
            assertAll(
                    () -> assertEquals(1_000, src.balanceCents()),
                    () -> assertEquals(0, dst.balanceCents()),
                    () -> assertEquals(1, src.history().size()),
                    () -> assertTrue(dst.history().isEmpty()),
                    () -> assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, src.remainingDailyLimitCents()));
        }

        @Test
        void transferWithInsufficientFundsIsAtomic() {
            src.deposit(100);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> src.transferTo(dst, 101));
            assertEquals(1, ex.shortfallCents());
            assertAll(
                    () -> assertEquals(100, src.balanceCents()),
                    () -> assertEquals(0, dst.balanceCents()),
                    () -> assertEquals(1, src.history().size()),
                    () -> assertTrue(dst.history().isEmpty()),
                    () -> assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, src.remainingDailyLimitCents()));
        }

        @Test
        void transferOverDailyLimitIsAtomic() {
            src.deposit(100_000);
            assertThrows(IllegalStateException.class,
                    () -> src.transferTo(dst, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(100_000, src.balanceCents());
            assertEquals(0, dst.balanceCents());
            assertTrue(dst.history().isEmpty());
        }

        @Test
        void nullCheckedBeforeAmount() {
            assertThrows(NullPointerException.class, () -> src.transferTo(null, 0));
        }

        @Test
        void selfCheckedBeforeAmount() {
            assertThrows(IllegalArgumentException.class, () -> src.transferTo(src, 0));
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Monthly fee")
    class MonthlyFee {

        @Test
        void feeChargedWhenBalanceBelowMinimum() {
            BankAccount acc = account(0);
            acc.deposit(10_000);
            acc.applyMonthlyFee();
            assertEquals(10_000 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
            assertEquals(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS,
                    10_000 - BankAccount.MONTHLY_FEE_CENTS), acc.history().get(1));
        }

        @Test
        void feeChargedJustBelowMinimum() {
            BankAccount acc = account(0);
            acc.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
            acc.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS,
                    acc.balanceCents());
        }

        @Test
        void noFeeAtExactlyMinimum() {
            BankAccount acc = account(0);
            acc.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            acc.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, acc.balanceCents());
            assertEquals(1, acc.history().size());
        }

        @Test
        void noFeeAboveMinimum() {
            BankAccount acc = account(0);
            acc.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
            acc.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, acc.balanceCents());
            assertEquals(1, acc.history().size());
        }

        @Test
        void feeOnZeroBalanceMayExceedOverdraftLimit() {
            BankAccount acc = account(0);
            acc.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS,
                    -BankAccount.MONTHLY_FEE_CENTS)), acc.history());
        }

        @Test
        void feeAtOverdraftLimitGoesBeyondIt() {
            BankAccount acc = account(1_000);
            acc.withdraw(1_000);
            acc.applyMonthlyFee();
            assertEquals(-1_000 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        }

        @Test
        void withdrawAfterFeePushedBelowLimitReportsFullShortfall() {
            BankAccount acc = account(0);
            acc.applyMonthlyFee(); // balance -500
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> acc.withdraw(1));
            assertEquals(BankAccount.MONTHLY_FEE_CENTS + 1, ex.shortfallCents());
        }

        @Test
        void feeAppliesRepeatedly() {
            BankAccount acc = account(0);
            acc.applyMonthlyFee();
            acc.applyMonthlyFee();
            acc.applyMonthlyFee();
            assertEquals(-3 * BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
            assertEquals(3, acc.history().size());
        }

        @Test
        void feeDoesNotCountTowardsDailyLimit() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.applyMonthlyFee();
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        }

        @Test
        void feeChargedOnFrozenAccount() {
            BankAccount acc = account(0);
            acc.deposit(1_000);
            acc.freeze();
            acc.applyMonthlyFee();
            assertEquals(1_000 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
            assertEquals(Status.FROZEN, acc.status());
        }

        @Test
        void feeIgnoredOnClosedAccount() {
            BankAccount acc = account(0);
            acc.close();
            assertDoesNotThrow(acc::applyMonthlyFee);
            assertEquals(0, acc.balanceCents());
            assertTrue(acc.history().isEmpty());
        }

        @Test
        void accountWithFeeDebtCannotBeClosed() {
            BankAccount acc = account(0);
            acc.applyMonthlyFee();
            assertThrows(IllegalStateException.class, acc::close);
            acc.deposit(BankAccount.MONTHLY_FEE_CENTS);
            acc.close();
            assertEquals(Status.CLOSED, acc.status());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("Status transitions")
    class StatusTransitions {

        @Test
        void freezeActiveAccount() {
            BankAccount acc = account(0);
            acc.freeze();
            assertEquals(Status.FROZEN, acc.status());
        }

        @Test
        void freezeFrozenAccountThrows() {
            BankAccount acc = account(0);
            acc.freeze();
            assertThrows(IllegalStateException.class, acc::freeze);
            assertEquals(Status.FROZEN, acc.status());
        }

        @Test
        void unfreezeFrozenAccount() {
            BankAccount acc = account(0);
            acc.freeze();
            acc.unfreeze();
            assertEquals(Status.ACTIVE, acc.status());
        }

        @Test
        void unfreezeActiveAccountThrows() {
            BankAccount acc = account(0);
            assertThrows(IllegalStateException.class, acc::unfreeze);
            assertEquals(Status.ACTIVE, acc.status());
        }

        @Test
        void closeActiveAccountWithZeroBalance() {
            BankAccount acc = account(0);
            acc.close();
            assertEquals(Status.CLOSED, acc.status());
        }

        @Test
        void closeFrozenAccountWithZeroBalance() {
            BankAccount acc = account(0);
            acc.freeze();
            acc.close();
            assertEquals(Status.CLOSED, acc.status());
        }

        @Test
        void closeAfterBalanceReturnsToZero() {
            BankAccount acc = account(0);
            acc.deposit(500);
            acc.withdraw(500);
            acc.close();
            assertEquals(Status.CLOSED, acc.status());
        }

        @Test
        void closeWithPositiveBalanceThrows() {
            BankAccount acc = account(0);
            acc.deposit(1);
            assertThrows(IllegalStateException.class, acc::close);
            assertEquals(Status.ACTIVE, acc.status());
        }

        @Test
        void closeWithNegativeBalanceThrows() {
            BankAccount acc = account(1_000);
            acc.withdraw(1);
            assertThrows(IllegalStateException.class, acc::close);
            assertEquals(Status.ACTIVE, acc.status());
        }

        @Test
        void closeFrozenWithNonZeroBalanceThrows() {
            BankAccount acc = account(0);
            acc.deposit(100);
            acc.freeze();
            assertThrows(IllegalStateException.class, acc::close);
            assertEquals(Status.FROZEN, acc.status());
        }

        @Test
        void closedAccountCannotChangeStatus() {
            BankAccount acc = account(0);
            acc.close();
            assertThrows(IllegalStateException.class, acc::close);
            assertThrows(IllegalStateException.class, acc::freeze);
            assertThrows(IllegalStateException.class, acc::unfreeze);
            assertEquals(Status.CLOSED, acc.status());
        }

        @Test
        void statusChangesDoNotAddHistory() {
            BankAccount acc = account(0);
            acc.freeze();
            acc.unfreeze();
            acc.close();
            assertTrue(acc.history().isEmpty());
        }
    }

    // ------------------------------------------------------------------
    @Nested
    @DisplayName("History and records")
    class History {

        @Test
        void historyIsUnmodifiable() {
            BankAccount acc = account(0);
            acc.deposit(100);
            List<Transaction> h = acc.history();
            assertThrows(UnsupportedOperationException.class,
                    () -> h.add(new Transaction(TransactionType.DEPOSIT, 1, 1)));
            assertThrows(UnsupportedOperationException.class, () -> h.remove(0));
            assertThrows(UnsupportedOperationException.class, h::clear);
            assertEquals(1, acc.history().size());
        }

        @Test
        void historyIsLiveViewInOrder() {
            BankAccount acc = account(1_000);
            List<Transaction> view = acc.history();
            acc.deposit(2_000);
            acc.withdraw(500);
            acc.applyMonthlyFee();
            BankAccount other = account("OTHER", 0);
            acc.transferTo(other, 1_000);

            assertEquals(List.of(
                    new Transaction(TransactionType.DEPOSIT, 2_000, 2_000),
                    new Transaction(TransactionType.WITHDRAWAL, 500, 1_500),
                    new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS, 1_000),
                    new Transaction(TransactionType.TRANSFER_OUT, 1_000, 0)), view);
            assertEquals(List.of(new Transaction(TransactionType.TRANSFER_IN, 1_000, 1_000)), other.history());
        }

        @Test
        void transactionRecordAccessorsAndEquality() {
            Transaction t = new Transaction(TransactionType.WITHDRAWAL, 250, -50);
            assertEquals(TransactionType.WITHDRAWAL, t.type());
            assertEquals(250, t.amountCents());
            assertEquals(-50, t.balanceAfterCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 250, -50), t);
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 250, -50).hashCode(), t.hashCode());
            assertNotEquals(new Transaction(TransactionType.DEPOSIT, 250, -50), t);
        }

        @Test
        void insufficientFundsExceptionDirectConstruction() {
            InsufficientFundsException ex = new InsufficientFundsException(42);
            assertEquals(42, ex.shortfallCents());
            assertEquals("insufficient funds, short by 42 cents", ex.getMessage());
        }

        @Test
        void constantsHaveDocumentedValues() {
            assertAll(
                    () -> assertEquals(1_000_000, BankAccount.MAX_DEPOSIT_CENTS),
                    () -> assertEquals(50_000, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS),
                    () -> assertEquals(100_000, BankAccount.MINIMUM_BALANCE_CENTS),
                    () -> assertEquals(500, BankAccount.MONTHLY_FEE_CENTS));
        }

        @Test
        void enumsHaveExpectedValues() {
            assertEquals(3, Status.values().length);
            assertSame(Status.ACTIVE, Status.valueOf("ACTIVE"));
            assertEquals(5, TransactionType.values().length);
            assertSame(TransactionType.FEE, TransactionType.valueOf("FEE"));
        }
    }
}
