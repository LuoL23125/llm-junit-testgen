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
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class BankAccountTest {

    /** A controllable clock so daily-limit behavior is deterministic. */
    private static final class MutableClock extends Clock {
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

    private MutableClock clock;
    private BankAccount account;

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2024-03-15T10:00:00Z"), ZoneOffset.UTC);
        account = newAccount("acc-1", 0);
    }

    private BankAccount newAccount(String id, long overdraftLimitCents) {
        return new BankAccount(id, overdraftLimitCents, clock);
    }

    // ------------------------------------------------------------------
    // Construction
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Constructor")
    class ConstructorTests {

        @Test
        void validArgumentsInitializeState() {
            BankAccount a = newAccount("acc-42", 2_000);
            assertEquals("acc-42", a.id());
            assertEquals(2_000, a.overdraftLimitCents());
            assertEquals(0, a.balanceCents());
            assertEquals(Status.ACTIVE, a.status());
            assertTrue(a.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void zeroOverdraftLimitIsAllowed() {
            BankAccount a = newAccount("acc", 0);
            assertEquals(0, a.overdraftLimitCents());
        }

        @Test
        void twoArgConstructorUsesSystemClockAndWorks() {
            BankAccount a = new BankAccount("sys", 100);
            assertEquals("sys", a.id());
            assertEquals(100, a.overdraftLimitCents());
            assertEquals(Status.ACTIVE, a.status());
            assertEquals(0, a.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
            a.deposit(1_000);
            a.withdraw(400);
            assertEquals(600, a.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 400, a.remainingDailyLimitCents());
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " ", "   ", "\t\n"})
        void nullOrBlankIdThrows(String id) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, clock));
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"", " "})
        void nullOrBlankIdThrowsWithTwoArgConstructor(String id) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0));
        }

        @ParameterizedTest
        @ValueSource(longs = {-1, -100, Long.MIN_VALUE})
        void negativeOverdraftLimitThrows(long limit) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("acc", limit, clock));
        }

        @Test
        void nullClockThrowsNpe() {
            assertThrows(NullPointerException.class, () -> new BankAccount("acc", 0, null));
        }

        @Test
        void idIsValidatedBeforeClock() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, null));
        }

        @Test
        void overdraftLimitIsValidatedBeforeClock() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("acc", -1, null));
        }
    }

    // ------------------------------------------------------------------
    // Deposit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("deposit")
    class DepositTests {

        @Test
        void depositIncreasesBalanceAndRecordsTransaction() {
            account.deposit(2_500);
            assertEquals(2_500, account.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.DEPOSIT, 2_500, 2_500)), account.history());
        }

        @Test
        void multipleDepositsAccumulate() {
            account.deposit(100);
            account.deposit(200);
            account.deposit(300);
            assertEquals(600, account.balanceCents());
            assertEquals(3, account.history().size());
            assertEquals(600, account.history().get(2).balanceAfterCents());
        }

        @Test
        void smallestValidDeposit() {
            account.deposit(1);
            assertEquals(1, account.balanceCents());
        }

        @Test
        void depositExactlyMaxIsAllowed() {
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        }

        @Test
        void maxLimitIsPerDepositNotCumulative() {
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(2 * BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {BankAccount.MAX_DEPOSIT_CENTS + 1, 5_000_000, Long.MAX_VALUE})
        void depositAboveMaxThrows(long cents) {
            assertThrows(IllegalArgumentException.class, () -> account.deposit(cents));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -1_000, Long.MIN_VALUE})
        void nonPositiveDepositThrows(long cents) {
            assertThrows(IllegalArgumentException.class, () -> account.deposit(cents));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void depositIntoFrozenAccountIsAllowed() {
            account.freeze();
            account.deposit(1_000);
            assertEquals(1_000, account.balanceCents());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void depositIntoClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.deposit(1_000));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void invalidAmountIsReportedBeforeClosedStatus() {
            account.close();
            assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
            assertThrows(IllegalArgumentException.class, () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        }

        @Test
        void depositDoesNotAffectDailyWithdrawalLimit() {
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Withdraw
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("withdraw")
    class WithdrawTests {

        @Test
        void withdrawDecreasesBalanceAndRecordsTransaction() {
            account.deposit(10_000);
            account.withdraw(3_000);
            assertEquals(7_000, account.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 3_000, 7_000), account.history().get(1));
        }

        @Test
        void withdrawEntireBalanceLeavesZero() {
            account.deposit(5_000);
            account.withdraw(5_000);
            assertEquals(0, account.balanceCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -50_000, Long.MIN_VALUE})
        void nonPositiveWithdrawThrows(long cents) {
            account.deposit(10_000);
            assertThrows(IllegalArgumentException.class, () -> account.withdraw(cents));
            assertEquals(10_000, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @Test
        void withdrawWithNoOverdraftAndNoFundsThrowsInsufficientFunds() {
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> account.withdraw(1));
            assertEquals(1, ex.shortfallCents());
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void withdrawDownToExactlyNegativeOverdraftLimitIsAllowed() {
            BankAccount a = newAccount("od", 1_000);
            a.withdraw(1_000);
            assertEquals(-1_000, a.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 1_000, -1_000), a.history().get(0));
        }

        @Test
        void withdrawWithPartialBalanceIntoOverdraft() {
            BankAccount a = newAccount("od", 1_000);
            a.deposit(500);
            a.withdraw(1_500);
            assertEquals(-1_000, a.balanceCents());
        }

        @ParameterizedTest(name = "overdraft={0}, deposit={1}, withdraw={2} -> shortfall={3}")
        @CsvSource({
            "0,    0,    1,     1",
            "1000, 0,    1001,  1",
            "1000, 0,    1500,  500",
            "1000, 500,  2000,  500",
            "0,    0,    50000, 50000",
            "0,    100,  101,   1"
        })
        void withdrawBelowOverdraftLimitReportsShortfall(long overdraft, long deposit, long withdraw, long shortfall) {
            BankAccount a = newAccount("od", overdraft);
            if (deposit > 0) {
                a.deposit(deposit);
            }
            int historyBefore = a.history().size();
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> a.withdraw(withdraw));
            assertEquals(shortfall, ex.shortfallCents());
            assertEquals(deposit, a.balanceCents());
            assertEquals(historyBefore, a.history().size());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void withdrawFromFrozenAccountThrows() {
            account.deposit(10_000);
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.withdraw(100));
            assertEquals(10_000, account.balanceCents());
        }

        @Test
        void withdrawFromClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.withdraw(100));
        }

        @Test
        void invalidAmountIsReportedBeforeStatus() {
            account.freeze();
            assertThrows(IllegalArgumentException.class, () -> account.withdraw(0));
        }

        @Test
        void withdrawWorksAgainAfterUnfreeze() {
            account.deposit(1_000);
            account.freeze();
            account.unfreeze();
            account.withdraw(400);
            assertEquals(600, account.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Daily withdrawal limit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Daily withdrawal limit")
    class DailyLimitTests {

        @BeforeEach
        void fund() {
            account.deposit(500_000);
        }

        @Test
        void remainingLimitDecreasesWithWithdrawals() {
            account.withdraw(20_000);
            assertEquals(30_000, account.remainingDailyLimitCents());
            account.withdraw(5_000);
            assertEquals(25_000, account.remainingDailyLimitCents());
        }

        @Test
        void withdrawExactlyDailyLimitIsAllowed() {
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, account.remainingDailyLimitCents());
            assertEquals(500_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
        }

        @Test
        void singleWithdrawalAboveDailyLimitThrows() {
            assertThrows(IllegalStateException.class,
                    () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(500_000, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void cumulativeWithdrawalsAboveDailyLimitThrow() {
            account.withdraw(30_000);
            account.withdraw(20_000);
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));
            assertEquals(500_000 - 50_000, account.balanceCents());
            assertEquals(3, account.history().size());
        }

        @Test
        void failedOverLimitWithdrawalDoesNotConsumeLimit() {
            account.withdraw(40_000);
            assertThrows(IllegalStateException.class, () -> account.withdraw(10_001));
            assertEquals(10_000, account.remainingDailyLimitCents());
            account.withdraw(10_000);
            assertEquals(0, account.remainingDailyLimitCents());
        }

        @Test
        void dailyLimitIsCheckedBeforeOverdraft() {
            BankAccount a = newAccount("poor", 0);
            assertThrows(IllegalStateException.class,
                    () -> a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
        }

        @Test
        void failedInsufficientFundsDoesNotConsumeLimit() {
            BankAccount a = newAccount("poor", 0);
            a.deposit(100);
            assertThrows(InsufficientFundsException.class, () -> a.withdraw(200));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }

        @Test
        void limitResetsWhenDateChanges() {
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, account.remainingDailyLimitCents());
            clock.advance(Duration.ofDays(1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(500_000 - 2 * BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
        }

        @Test
        void limitDoesNotResetLaterOnSameDay() {
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            clock.advance(Duration.ofHours(13)); // 10:00 -> 23:00 UTC, same date
            assertEquals(0, account.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        }

        @Test
        void limitResetsAtMidnight() {
            MutableClock lateClock = new MutableClock(Instant.parse("2024-03-15T23:59:59Z"), ZoneOffset.UTC);
            BankAccount a = new BankAccount("late", 0, lateClock);
            a.deposit(200_000);
            a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> a.withdraw(1));
            lateClock.advance(Duration.ofSeconds(1));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
            a.withdraw(1);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1, a.remainingDailyLimitCents());
        }

        @Test
        void transfersCountTowardsDailyLimit() {
            BankAccount target = newAccount("target", 0);
            account.withdraw(30_000);
            account.transferTo(target, 20_000);
            assertEquals(0, account.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1));
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));
            assertEquals(20_000, target.balanceCents());
        }

        @Test
        void monthlyFeeDoesNotCountTowardsDailyLimit() {
            BankAccount a = newAccount("fee", 0);
            a.applyMonthlyFee();
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Transfer
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("transferTo")
    class TransferTests {

        private BankAccount target;

        @BeforeEach
        void setUpTarget() {
            account.deposit(10_000);
            target = newAccount("acc-2", 0);
        }

        @Test
        void successfulTransferMovesMoneyAndRecordsBothSides() {
            account.transferTo(target, 4_000);
            assertEquals(6_000, account.balanceCents());
            assertEquals(4_000, target.balanceCents());
            assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 4_000, 6_000), account.history().get(1));
            assertEquals(List.of(new Transaction(TransactionType.TRANSFER_IN, 4_000, 4_000)), target.history());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 4_000, account.remainingDailyLimitCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());
        }

        @Test
        void transferEntireBalance() {
            account.transferTo(target, 10_000);
            assertEquals(0, account.balanceCents());
            assertEquals(10_000, target.balanceCents());
        }

        @Test
        void transferIntoOverdraftUpToLimit() {
            BankAccount sender = newAccount("od", 2_000);
            sender.transferTo(target, 2_000);
            assertEquals(-2_000, sender.balanceCents());
            assertEquals(2_000, target.balanceCents());
        }

        @Test
        void transferToAccountWithSameIdButDifferentInstanceIsAllowed() {
            BankAccount twin = newAccount("acc-1", 0);
            account.transferTo(twin, 1_000);
            assertEquals(9_000, account.balanceCents());
            assertEquals(1_000, twin.balanceCents());
        }

        @Test
        void nullTargetThrowsNpe() {
            assertThrows(NullPointerException.class, () -> account.transferTo(null, 100));
            assertEquals(10_000, account.balanceCents());
        }

        @Test
        void nullTargetIsCheckedBeforeAmount() {
            assertThrows(NullPointerException.class, () -> account.transferTo(null, 0));
        }

        @Test
        void transferToSelfThrows() {
            assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 100));
            assertEquals(10_000, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -10_000, Long.MIN_VALUE})
        void nonPositiveTransferThrows(long cents) {
            assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, cents));
            assertEquals(10_000, account.balanceCents());
            assertEquals(0, target.balanceCents());
        }

        @Test
        void insufficientFundsLeavesBothAccountsUnchanged() {
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> account.transferTo(target, 10_001));
            assertEquals(1, ex.shortfallCents());
            assertEquals(10_000, account.balanceCents());
            assertEquals(0, target.balanceCents());
            assertEquals(1, account.history().size());
            assertTrue(target.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void overDailyLimitLeavesBothAccountsUnchanged() {
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertThrows(IllegalStateException.class,
                    () -> account.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(10_000 + BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void closedTargetLeavesBothAccountsUnchanged() {
            target.close();
            assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1_000));
            assertEquals(10_000, account.balanceCents());
            assertEquals(1, account.history().size());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
            assertEquals(Status.CLOSED, target.status());
        }

        @Test
        void frozenTargetCanReceive() {
            target.freeze();
            account.transferTo(target, 2_500);
            assertEquals(2_500, target.balanceCents());
            assertEquals(Status.FROZEN, target.status());
            assertEquals(7_500, account.balanceCents());
        }

        @Test
        void frozenSenderCannotSend() {
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
            assertEquals(10_000, account.balanceCents());
            assertEquals(0, target.balanceCents());
        }

        @Test
        void closedSenderCannotSend() {
            BankAccount closed = newAccount("closed", 0);
            closed.close();
            assertThrows(IllegalStateException.class, () -> closed.transferTo(target, 100));
            assertEquals(0, target.balanceCents());
        }

        @Test
        void transferInDoesNotAffectTargetDailyLimit() {
            account.transferTo(target, 5_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Monthly fee
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("applyMonthlyFee")
    class MonthlyFeeTests {

        @ParameterizedTest(name = "balance {0} -> {1}")
        @CsvSource({
            "1,      -499",
            "500,    0",
            "99999,  99499",
            "100000, 100000",
            "100001, 100001",
            "500000, 500000"
        })
        void feeChargedOnlyBelowMinimumBalance(long deposit, long expected) {
            account.deposit(deposit);
            account.applyMonthlyFee();
            assertEquals(expected, account.balanceCents());
        }

        @Test
        void feeIsRecordedInHistory() {
            account.deposit(1_000);
            account.applyMonthlyFee();
            assertEquals(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS, 500),
                    account.history().get(1));
        }

        @Test
        void noFeeMeansNoHistoryEntry() {
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            account.applyMonthlyFee();
            assertEquals(1, account.history().size());
        }

        @Test
        void feeOnZeroBalanceGoesNegativeEvenWithoutOverdraft() {
            account.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        }

        @Test
        void feeCanTakeBalanceBelowOverdraftLimit() {
            BankAccount a = newAccount("od", 100);
            a.withdraw(100);
            assertEquals(-100, a.balanceCents());
            a.applyMonthlyFee();
            assertEquals(-600, a.balanceCents());
            assertEquals(new Transaction(TransactionType.FEE, 500, -600), a.history().get(1));
        }

        @Test
        void feeIsChargedRepeatedly() {
            account.applyMonthlyFee();
            account.applyMonthlyFee();
            account.applyMonthlyFee();
            assertEquals(-1_500, account.balanceCents());
            assertEquals(3, account.history().size());
        }

        @Test
        void feeIsChargedOnFrozenAccount() {
            account.deposit(1_000);
            account.freeze();
            account.applyMonthlyFee();
            assertEquals(500, account.balanceCents());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void feeIsIgnoredOnClosedAccount() {
            account.close();
            account.applyMonthlyFee();
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void accountWithFeeDebtCannotBeClosed() {
            account.applyMonthlyFee();
            assertThrows(IllegalStateException.class, () -> account.close());
            assertEquals(Status.ACTIVE, account.status());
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
            account.freeze();
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void freezeFrozenAccountThrows() {
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.freeze());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void freezeClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.freeze());
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void unfreezeFrozenAccount() {
            account.freeze();
            account.unfreeze();
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void unfreezeActiveAccountThrows() {
            assertThrows(IllegalStateException.class, () -> account.unfreeze());
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void unfreezeClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.unfreeze());
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void freezeUnfreezeCycleCanRepeat() {
            account.freeze();
            account.unfreeze();
            account.freeze();
            assertEquals(Status.FROZEN, account.status());
            account.unfreeze();
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void closeActiveAccountWithZeroBalance() {
            account.close();
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closeFrozenAccountWithZeroBalance() {
            account.freeze();
            account.close();
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closeAfterBalanceReturnsToZero() {
            account.deposit(5_000);
            account.withdraw(5_000);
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
            BankAccount a = newAccount("od", 1_000);
            a.withdraw(1);
            assertThrows(IllegalStateException.class, () -> a.close());
            assertEquals(Status.ACTIVE, a.status());
        }

        @Test
        void closeFrozenAccountWithBalanceThrows() {
            account.deposit(100);
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.close());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void closeAlreadyClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.close());
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closedAccountRejectsAllMoneyOperationsExceptFee() {
            BankAccount other = newAccount("other", 0);
            other.deposit(1_000);
            account.close();
            assertThrows(IllegalStateException.class, () -> account.deposit(100));
            assertThrows(IllegalStateException.class, () -> account.withdraw(100));
            assertThrows(IllegalStateException.class, () -> account.transferTo(other, 100));
            assertThrows(IllegalStateException.class, () -> other.transferTo(account, 100));
            account.applyMonthlyFee();
            assertEquals(0, account.balanceCents());
            assertEquals(1_000, other.balanceCents());
            assertTrue(account.history().isEmpty());
        }
    }

    // ------------------------------------------------------------------
    // History
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("history")
    class HistoryTests {

        @Test
        void historyRecordsAllOperationsInOrder() {
            BankAccount other = newAccount("other", 0);
            account.deposit(10_000);
            account.withdraw(3_000);
            account.transferTo(other, 2_000);
            account.applyMonthlyFee();

            assertEquals(List.of(
                    new Transaction(TransactionType.DEPOSIT, 10_000, 10_000),
                    new Transaction(TransactionType.WITHDRAWAL, 3_000, 7_000),
                    new Transaction(TransactionType.TRANSFER_OUT, 2_000, 5_000),
                    new Transaction(TransactionType.FEE, 500, 4_500)),
                    account.history());
            assertEquals(List.of(new Transaction(TransactionType.TRANSFER_IN, 2_000, 2_000)), other.history());
            assertEquals(4_500, account.balanceCents());
        }

        @Test
        void transactionAmountsAreAlwaysPositive() {
            BankAccount other = newAccount("other", 0);
            account.deposit(10_000);
            account.withdraw(1_000);
            account.transferTo(other, 1_000);
            account.applyMonthlyFee();
            for (Transaction t : account.history()) {
                assertTrue(t.amountCents() > 0, "amount should be positive: " + t);
            }
        }

        @Test
        void failedOperationsAreNotRecorded() {
            BankAccount other = newAccount("other", 0);
            assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
            assertThrows(InsufficientFundsException.class, () -> account.withdraw(1));
            assertThrows(InsufficientFundsException.class, () -> account.transferTo(other, 1));
            assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 1));
            assertTrue(account.history().isEmpty());
            assertTrue(other.history().isEmpty());
        }

        @Test
        void statusChangesAreNotRecorded() {
            account.freeze();
            account.unfreeze();
            account.close();
            assertTrue(account.history().isEmpty());
        }

        @Test
        void historyIsUnmodifiable() {
            account.deposit(100);
            List<Transaction> history = account.history();
            assertThrows(UnsupportedOperationException.class,
                    () -> history.add(new Transaction(TransactionType.DEPOSIT, 1, 1)));
            assertThrows(UnsupportedOperationException.class, () -> history.remove(0));
            assertThrows(UnsupportedOperationException.class, history::clear);
            assertEquals(1, account.history().size());
        }

        @Test
        void historyIsALiveView() {
            List<Transaction> history = account.history();
            assertTrue(history.isEmpty());
            account.deposit(250);
            assertEquals(1, history.size());
            assertEquals(new Transaction(TransactionType.DEPOSIT, 250, 250), history.get(0));
        }
    }

    // ------------------------------------------------------------------
    // Value types
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Supporting types")
    class SupportingTypeTests {

        @Test
        void insufficientFundsExceptionExposesShortfallAndMessage() {
            InsufficientFundsException ex = new InsufficientFundsException(250);
            assertEquals(250, ex.shortfallCents());
            assertEquals("insufficient funds, short by 250 cents", ex.getMessage());
            assertTrue(ex instanceof RuntimeException);
        }

        @Test
        void thrownInsufficientFundsExceptionHasMatchingMessage() {
            BankAccount a = newAccount("od", 1_000);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> a.withdraw(1_300));
            assertEquals(300, ex.shortfallCents());
            assertEquals("insufficient funds, short by 300 cents", ex.getMessage());
        }

        @Test
        void transactionRecordAccessorsAndEquality() {
            Transaction t = new Transaction(TransactionType.FEE, 500, -500);
            assertSame(TransactionType.FEE, t.type());
            assertEquals(500, t.amountCents());
            assertEquals(-500, t.balanceAfterCents());
            assertEquals(new Transaction(TransactionType.FEE, 500, -500), t);
            assertEquals(t.hashCode(), new Transaction(TransactionType.FEE, 500, -500).hashCode());
        }

        @Test
        void constantsHaveDocumentedValues() {
            assertEquals(1_000_000, BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(50_000, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(100_000, BankAccount.MINIMUM_BALANCE_CENTS);
            assertEquals(500, BankAccount.MONTHLY_FEE_CENTS);
        }
    }
}
