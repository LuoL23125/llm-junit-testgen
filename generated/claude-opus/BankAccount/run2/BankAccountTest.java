package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

import edu.neu.testgen.BankAccount.InsufficientFundsException;
import edu.neu.testgen.BankAccount.Status;
import edu.neu.testgen.BankAccount.Transaction;
import edu.neu.testgen.BankAccount.TransactionType;

class BankAccountTest {

    /** A controllable clock for testing date-dependent behavior. */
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
        public Clock withZone(ZoneId newZone) {
            return new MutableClock(instant, newZone);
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

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-03-15T10:00:00Z"), ZoneOffset.UTC);
    }

    private BankAccount newAccount(long overdraftLimitCents) {
        return new BankAccount("ACC-1", overdraftLimitCents, clock);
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
        void newAccountHasExpectedInitialState() {
            BankAccount account = newAccount(2_000);
            assertEquals("ACC-1", account.id());
            assertEquals(0, account.balanceCents());
            assertEquals(Status.ACTIVE, account.status());
            assertEquals(2_000, account.overdraftLimitCents());
            assertTrue(account.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void twoArgConstructorUsesSystemClockAndWorks() {
            BankAccount account = new BankAccount("SYS", 0);
            assertEquals("SYS", account.id());
            assertEquals(0, account.overdraftLimitCents());
            assertEquals(Status.ACTIVE, account.status());
            account.deposit(1_000);
            account.withdraw(400);
            assertEquals(600, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 400, account.remainingDailyLimitCents());
        }

        @Test
        void zeroOverdraftLimitIsAllowed() {
            BankAccount account = newAccount(0);
            assertEquals(0, account.overdraftLimitCents());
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
        void negativeOverdraftLimitThrows(long limit) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("A", limit, clock));
        }

        @Test
        void nullClockThrowsNullPointerException() {
            assertThrows(NullPointerException.class, () -> new BankAccount("A", 0, null));
        }

        @Test
        void invalidIdIsCheckedBeforeNullClock() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(" ", 0, null));
        }

        @Test
        void negativeLimitIsCheckedBeforeNullClock() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount("A", -1, null));
        }
    }

    // ------------------------------------------------------------------
    // Deposits
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Deposit")
    class DepositTests {

        @Test
        void depositIncreasesBalanceAndRecordsHistory() {
            BankAccount account = newAccount(0);
            account.deposit(1_500);
            assertEquals(1_500, account.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.DEPOSIT, 1_500, 1_500)), account.history());
        }

        @Test
        void multipleDepositsAccumulate() {
            BankAccount account = newAccount(0);
            account.deposit(100);
            account.deposit(250);
            assertEquals(350, account.balanceCents());
            assertEquals(2, account.history().size());
            assertEquals(new Transaction(TransactionType.DEPOSIT, 250, 350), account.history().get(1));
        }

        @Test
        void depositOfOneCentIsAllowed() {
            BankAccount account = newAccount(0);
            account.deposit(1);
            assertEquals(1, account.balanceCents());
        }

        @Test
        void depositOfExactlyMaxIsAllowed() {
            BankAccount account = newAccount(0);
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        }

        @Test
        void depositAboveMaxThrowsAndChangesNothing() {
            BankAccount account = newAccount(0);
            assertThrows(IllegalArgumentException.class,
                    () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -1_000, Long.MIN_VALUE})
        void nonPositiveDepositThrows(long amount) {
            BankAccount account = newAccount(0);
            assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void depositDoesNotAffectDailyWithdrawalLimit() {
            BankAccount account = newAccount(0);
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void depositIntoFrozenAccountIsAllowed() {
            BankAccount account = newAccount(0);
            account.freeze();
            account.deposit(700);
            assertEquals(700, account.balanceCents());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void depositIntoClosedAccountThrows() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalStateException.class, () -> account.deposit(100));
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void invalidAmountIsCheckedBeforeClosedStatus() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
            assertThrows(IllegalArgumentException.class,
                    () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        }

        @Test
        void depositIntoOverdrawnAccountReducesDebt() {
            BankAccount account = newAccount(1_000);
            account.withdraw(800);
            account.deposit(300);
            assertEquals(-500, account.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Withdrawals
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Withdraw")
    class WithdrawTests {

        @Test
        void withdrawDecreasesBalanceAndRecordsHistory() {
            BankAccount account = newAccount(0);
            account.deposit(1_000);
            account.withdraw(400);
            assertEquals(600, account.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 400, 600), account.history().get(1));
            assertEquals(2, account.history().size());
        }

        @Test
        void withdrawEntireBalanceWithNoOverdraft() {
            BankAccount account = newAccount(0);
            account.deposit(500);
            account.withdraw(500);
            assertEquals(0, account.balanceCents());
        }

        @Test
        void withdrawOneCentBeyondBalanceWithNoOverdraftThrows() {
            BankAccount account = newAccount(0);
            account.deposit(500);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> account.withdraw(501));
            assertEquals(1, ex.shortfallCents());
            assertEquals(500, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @Test
        void withdrawDownToExactlyOverdraftLimitIsAllowed() {
            BankAccount account = newAccount(1_000);
            account.withdraw(1_000);
            assertEquals(-1_000, account.balanceCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 1_000, -1_000), account.history().get(0));
        }

        @Test
        void withdrawBelowOverdraftLimitThrowsWithShortfall() {
            BankAccount account = newAccount(1_000);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> account.withdraw(1_001));
            assertEquals(1, ex.shortfallCents());
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @Test
        void shortfallIsComputedRelativeToOverdraftLimit() {
            BankAccount account = newAccount(500);
            account.deposit(100);
            // new balance would be -600, limit is -500 => short by 100
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> account.withdraw(700));
            assertEquals(100, ex.shortfallCents());
            assertTrue(ex.getMessage().contains("100"));
        }

        @Test
        void insufficientFundsExceptionStoresShortfall() {
            InsufficientFundsException ex = new InsufficientFundsException(42);
            assertEquals(42, ex.shortfallCents());
            assertEquals("insufficient funds, short by 42 cents", ex.getMessage());
            assertTrue(ex instanceof RuntimeException);
        }

        @Test
        void failedWithdrawalDoesNotConsumeDailyLimit() {
            BankAccount account = newAccount(0);
            assertThrows(InsufficientFundsException.class, () -> account.withdraw(10_000));
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -500, Long.MIN_VALUE})
        void nonPositiveWithdrawalThrows(long amount) {
            BankAccount account = newAccount(0);
            account.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
            assertEquals(1_000, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @Test
        void withdrawFromFrozenAccountThrows() {
            BankAccount account = newAccount(0);
            account.deposit(1_000);
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.withdraw(100));
            assertEquals(1_000, account.balanceCents());
        }

        @Test
        void withdrawFromClosedAccountThrows() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalStateException.class, () -> account.withdraw(100));
        }

        @Test
        void invalidAmountIsCheckedBeforeStatus() {
            BankAccount account = newAccount(0);
            account.freeze();
            assertThrows(IllegalArgumentException.class, () -> account.withdraw(0));
        }

        @Test
        void withdrawAfterUnfreezeWorks() {
            BankAccount account = newAccount(0);
            account.deposit(1_000);
            account.freeze();
            account.unfreeze();
            account.withdraw(200);
            assertEquals(800, account.balanceCents());
        }
    }

    // ------------------------------------------------------------------
    // Daily withdrawal limit
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Daily withdrawal limit")
    class DailyLimitTests {

        @Test
        void remainingLimitDecreasesWithWithdrawals() {
            BankAccount account = newAccount(0);
            account.deposit(100_000);
            account.withdraw(30_000);
            assertEquals(20_000, account.remainingDailyLimitCents());
            account.withdraw(5_000);
            assertEquals(15_000, account.remainingDailyLimitCents());
        }

        @Test
        void withdrawingExactlyTheDailyLimitIsAllowed() {
            BankAccount account = newAccount(0);
            account.deposit(100_000);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, account.remainingDailyLimitCents());
            assertEquals(50_000, account.balanceCents());
        }

        @Test
        void exceedingDailyLimitInOneWithdrawalThrows() {
            BankAccount account = newAccount(0);
            account.deposit(100_000);
            assertThrows(IllegalStateException.class,
                    () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(100_000, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void exceedingDailyLimitAcrossWithdrawalsThrows() {
            BankAccount account = newAccount(0);
            account.deposit(100_000);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));
            assertEquals(50_000, account.balanceCents());
            assertEquals(2, account.history().size());
        }

        @Test
        void dailyLimitIsCheckedBeforeFunds() {
            BankAccount account = newAccount(0);
            // No funds at all, but limit is exceeded first => IllegalStateException, not InsufficientFunds
            IllegalStateException ex = assertThrows(IllegalStateException.class,
                    () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertTrue(!(ex instanceof InsufficientFundsException));
        }

        @Test
        void limitResetsOnNextDay() {
            BankAccount account = newAccount(0);
            account.deposit(200_000);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0, account.remainingDailyLimitCents());

            clock.advance(Duration.ofDays(1));

            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(100_000, account.balanceCents());
        }

        @Test
        void limitResetsExactlyAtMidnight() {
            clock = new MutableClock(Instant.parse("2026-03-15T23:59:59Z"), ZoneOffset.UTC);
            BankAccount account = newAccount(0);
            account.deposit(200_000);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));

            clock.advance(Duration.ofSeconds(1));

            account.withdraw(1);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1, account.remainingDailyLimitCents());
        }

        @Test
        void limitDoesNotResetWithinSameDay() {
            BankAccount account = newAccount(0);
            account.deposit(100_000);
            account.withdraw(40_000);
            clock.advance(Duration.ofHours(10)); // 10:00 -> 20:00 same day
            assertEquals(10_000, account.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> account.withdraw(10_001));
        }

        @Test
        void limitUsesClockZone() {
            // 2026-03-15T23:30Z is already 2026-03-16 in UTC+1
            clock = new MutableClock(Instant.parse("2026-03-15T22:30:00Z"), ZoneOffset.ofHours(1));
            BankAccount account = newAccount(0);
            account.deposit(200_000);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS); // local 23:30 on the 15th
            clock.advance(Duration.ofHours(1)); // local 00:30 on the 16th
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void transfersCountTowardsDailyLimit() {
            BankAccount source = newAccount("SRC", 0);
            BankAccount target = newAccount("TGT", 0);
            source.deposit(100_000);
            source.transferTo(target, 30_000);
            assertEquals(20_000, source.remainingDailyLimitCents());
            assertThrows(IllegalStateException.class, () -> source.withdraw(20_001));
            source.withdraw(20_000);
            assertEquals(0, source.remainingDailyLimitCents());
        }

        @Test
        void receivingTransferDoesNotAffectReceiverLimit() {
            BankAccount source = newAccount("SRC", 0);
            BankAccount target = newAccount("TGT", 0);
            source.deposit(100_000);
            source.transferTo(target, 30_000);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());
        }
    }

    // ------------------------------------------------------------------
    // Transfers
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Transfer")
    class TransferTests {

        private BankAccount source;
        private BankAccount target;

        @BeforeEach
        void createAccounts() {
            source = newAccount("SRC", 0);
            target = newAccount("TGT", 0);
        }

        @Test
        void transferMovesMoneyAndRecordsHistoryOnBothSides() {
            source.deposit(1_000);
            source.transferTo(target, 300);

            assertEquals(700, source.balanceCents());
            assertEquals(300, target.balanceCents());
            assertEquals(new Transaction(TransactionType.TRANSFER_OUT, 300, 700), source.history().get(1));
            assertEquals(List.of(new Transaction(TransactionType.TRANSFER_IN, 300, 300)), target.history());
        }

        @Test
        void transferIntoOverdraftUpToLimitIsAllowed() {
            BankAccount overdraftSource = newAccount("OD", 500);
            overdraftSource.transferTo(target, 500);
            assertEquals(-500, overdraftSource.balanceCents());
            assertEquals(500, target.balanceCents());
        }

        @Test
        void transferBeyondOverdraftLimitThrowsAndIsAtomic() {
            source.deposit(100);
            InsufficientFundsException ex =
                    assertThrows(InsufficientFundsException.class, () -> source.transferTo(target, 150));
            assertEquals(50, ex.shortfallCents());
            assertEquals(100, source.balanceCents());
            assertEquals(0, target.balanceCents());
            assertEquals(1, source.history().size());
            assertTrue(target.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, source.remainingDailyLimitCents());
        }

        @Test
        void transferToNullThrowsNullPointerException() {
            assertThrows(NullPointerException.class, () -> source.transferTo(null, 100));
        }

        @Test
        void nullTargetIsCheckedBeforeAmount() {
            assertThrows(NullPointerException.class, () -> source.transferTo(null, 0));
        }

        @Test
        void transferToSelfThrows() {
            source.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> source.transferTo(source, 100));
            assertEquals(1_000, source.balanceCents());
            assertEquals(1, source.history().size());
        }

        @Test
        void transferToDifferentAccountWithSameIdIsAllowed() {
            BankAccount twin = newAccount("SRC", 0);
            source.deposit(1_000);
            source.transferTo(twin, 100);
            assertEquals(900, source.balanceCents());
            assertEquals(100, twin.balanceCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0, -1, -1_000, Long.MIN_VALUE})
        void nonPositiveTransferThrows(long amount) {
            source.deposit(1_000);
            assertThrows(IllegalArgumentException.class, () -> source.transferTo(target, amount));
            assertEquals(1_000, source.balanceCents());
            assertEquals(0, target.balanceCents());
        }

        @Test
        void transferFromFrozenAccountThrowsAndIsAtomic() {
            source.deposit(1_000);
            source.freeze();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
            assertEquals(1_000, source.balanceCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void transferFromClosedAccountThrows() {
            source.close();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
            assertEquals(0, target.balanceCents());
        }

        @Test
        void transferToFrozenAccountIsAllowed() {
            source.deposit(1_000);
            target.freeze();
            source.transferTo(target, 400);
            assertEquals(600, source.balanceCents());
            assertEquals(400, target.balanceCents());
            assertEquals(Status.FROZEN, target.status());
        }

        @Test
        void transferToClosedAccountThrowsAndIsAtomic() {
            source.deposit(1_000);
            target.close();
            assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
            assertEquals(1_000, source.balanceCents());
            assertEquals(1, source.history().size());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, source.remainingDailyLimitCents());
        }

        @Test
        void transferExceedingDailyLimitThrowsAndIsAtomic() {
            source.deposit(100_000);
            assertThrows(IllegalStateException.class,
                    () -> source.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));
            assertEquals(100_000, source.balanceCents());
            assertEquals(0, target.balanceCents());
            assertTrue(target.history().isEmpty());
        }

        @Test
        void transferOfExactlyDailyLimitIsAllowed() {
            source.deposit(100_000);
            source.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(50_000, source.balanceCents());
            assertEquals(50_000, target.balanceCents());
            assertEquals(0, source.remainingDailyLimitCents());
        }

        @Test
        void transferIsNotSubjectToMaxDepositOnReceiver() {
            // Build up the source over several days, then send in chunks; a single transfer is limited by the
            // daily limit, which is far below MAX_DEPOSIT, so simply check that a regular transfer works
            source.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            source.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.balanceCents());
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
            BankAccount account = newAccount(0);
            account.deposit(10_000);
            account.applyMonthlyFee();
            assertEquals(10_000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            assertEquals(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS,
                    10_000 - BankAccount.MONTHLY_FEE_CENTS), account.history().get(1));
        }

        @Test
        void feeChargedWhenBalanceOneCentBelowMinimum() {
            BankAccount account = newAccount(0);
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
            account.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 1 - BankAccount.MONTHLY_FEE_CENTS,
                    account.balanceCents());
        }

        @Test
        void noFeeWhenBalanceExactlyAtMinimum() {
            BankAccount account = newAccount(0);
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            account.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @Test
        void noFeeWhenBalanceAboveMinimum() {
            BankAccount account = newAccount(0);
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
            account.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, account.balanceCents());
            assertEquals(1, account.history().size());
        }

        @Test
        void feeOnZeroBalanceGoesNegativeEvenWithNoOverdraft() {
            BankAccount account = newAccount(0);
            account.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            assertEquals(List.of(new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS,
                    -BankAccount.MONTHLY_FEE_CENTS)), account.history());
        }

        @Test
        void feeCanTakeBalanceBelowOverdraftLimit() {
            BankAccount account = newAccount(1_000);
            account.withdraw(1_000);
            account.applyMonthlyFee();
            assertEquals(-1_000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            // further withdrawals are now impossible
            assertThrows(InsufficientFundsException.class, () -> account.withdraw(1));
        }

        @Test
        void feeAppliedRepeatedly() {
            BankAccount account = newAccount(0);
            account.applyMonthlyFee();
            account.applyMonthlyFee();
            account.applyMonthlyFee();
            assertEquals(-3 * BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            assertEquals(3, account.history().size());
        }

        @Test
        void feeDoesNotCountTowardsDailyLimit() {
            BankAccount account = newAccount(0);
            account.applyMonthlyFee();
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        void feeChargedOnFrozenAccount() {
            BankAccount account = newAccount(0);
            account.freeze();
            account.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void feeIgnoredOnClosedAccount() {
            BankAccount account = newAccount(0);
            account.close();
            account.applyMonthlyFee();
            assertEquals(0, account.balanceCents());
            assertTrue(account.history().isEmpty());
            assertEquals(Status.CLOSED, account.status());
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
            BankAccount account = newAccount(0);
            account.freeze();
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void freezeFrozenAccountThrows() {
            BankAccount account = newAccount(0);
            account.freeze();
            assertThrows(IllegalStateException.class, account::freeze);
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void freezeClosedAccountThrows() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalStateException.class, account::freeze);
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void unfreezeFrozenAccount() {
            BankAccount account = newAccount(0);
            account.freeze();
            account.unfreeze();
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void unfreezeActiveAccountThrows() {
            BankAccount account = newAccount(0);
            assertThrows(IllegalStateException.class, account::unfreeze);
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void unfreezeClosedAccountThrows() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalStateException.class, account::unfreeze);
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void freezeUnfreezeCycleCanRepeat() {
            BankAccount account = newAccount(0);
            account.freeze();
            account.unfreeze();
            account.freeze();
            account.unfreeze();
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void closeActiveAccountWithZeroBalance() {
            BankAccount account = newAccount(0);
            account.close();
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closeFrozenAccountWithZeroBalance() {
            BankAccount account = newAccount(0);
            account.freeze();
            account.close();
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closeAfterBalanceReturnsToZero() {
            BankAccount account = newAccount(0);
            account.deposit(500);
            account.withdraw(500);
            account.close();
            assertEquals(Status.CLOSED, account.status());
            assertEquals(2, account.history().size());
        }

        @Test
        void closeWithPositiveBalanceThrows() {
            BankAccount account = newAccount(0);
            account.deposit(1);
            assertThrows(IllegalStateException.class, account::close);
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void closeWithNegativeBalanceThrows() {
            BankAccount account = newAccount(1_000);
            account.withdraw(1);
            assertThrows(IllegalStateException.class, account::close);
            assertEquals(Status.ACTIVE, account.status());
        }

        @Test
        void closeFrozenAccountWithBalanceThrows() {
            BankAccount account = newAccount(0);
            account.deposit(100);
            account.freeze();
            assertThrows(IllegalStateException.class, account::close);
            assertEquals(Status.FROZEN, account.status());
        }

        @Test
        void closeAlreadyClosedAccountThrows() {
            BankAccount account = newAccount(0);
            account.close();
            assertThrows(IllegalStateException.class, account::close);
            assertEquals(Status.CLOSED, account.status());
        }

        @Test
        void closedAccountRejectsAllMoneyOperations() {
            BankAccount account = newAccount(0);
            BankAccount other = newAccount("OTHER", 0);
            other.deposit(1_000);
            account.close();

            assertThrows(IllegalStateException.class, () -> account.deposit(1));
            assertThrows(IllegalStateException.class, () -> account.withdraw(1));
            assertThrows(IllegalStateException.class, () -> account.transferTo(other, 1));
            assertThrows(IllegalStateException.class, () -> other.transferTo(account, 1));

            assertEquals(0, account.balanceCents());
            assertEquals(1_000, other.balanceCents());
            assertEquals(Status.CLOSED, account.status());
        }
    }

    // ------------------------------------------------------------------
    // History
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("History")
    class HistoryTests {

        @Test
        void historyRecordsAllOperationsInOrder() {
            BankAccount account = newAccount(1_000);
            BankAccount other = newAccount("OTHER", 0);
            other.deposit(5_000);

            account.deposit(2_000);
            account.withdraw(500);
            account.transferTo(other, 1_000);
            other.transferTo(account, 200);
            account.applyMonthlyFee();

            List<Transaction> expected = List.of(
                    new Transaction(TransactionType.DEPOSIT, 2_000, 2_000),
                    new Transaction(TransactionType.WITHDRAWAL, 500, 1_500),
                    new Transaction(TransactionType.TRANSFER_OUT, 1_000, 500),
                    new Transaction(TransactionType.TRANSFER_IN, 200, 700),
                    new Transaction(TransactionType.FEE, BankAccount.MONTHLY_FEE_CENTS, 200));
            assertEquals(expected, account.history());
            assertEquals(200, account.balanceCents());
        }

        @Test
        void historyAmountsAreAlwaysPositive() {
            BankAccount account = newAccount(1_000);
            account.withdraw(800);
            account.applyMonthlyFee();
            for (Transaction t : account.history()) {
                assertTrue(t.amountCents() > 0);
            }
        }

        @Test
        void historyIsUnmodifiable() {
            BankAccount account = newAccount(0);
            account.deposit(100);
            List<Transaction> history = account.history();
            assertThrows(UnsupportedOperationException.class,
                    () -> history.add(new Transaction(TransactionType.DEPOSIT, 1, 1)));
            assertThrows(UnsupportedOperationException.class, history::clear);
            assertThrows(UnsupportedOperationException.class, () -> history.remove(0));
            assertEquals(1, account.history().size());
        }

        @Test
        void historyViewReflectsLaterChanges() {
            BankAccount account = newAccount(0);
            List<Transaction> view = account.history();
            assertTrue(view.isEmpty());
            account.deposit(100);
            assertEquals(1, view.size());
        }

        @Test
        void failedOperationsAreNotRecorded() {
            BankAccount account = newAccount(0);
            BankAccount other = newAccount("OTHER", 0);
            assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
            assertThrows(IllegalArgumentException.class,
                    () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertThrows(InsufficientFundsException.class, () -> account.withdraw(1));
            assertThrows(InsufficientFundsException.class, () -> account.transferTo(other, 1));
            assertTrue(account.history().isEmpty());
            assertTrue(other.history().isEmpty());
        }

        @Test
        void transactionRecordAccessorsAndEquality() {
            Transaction t = new Transaction(TransactionType.WITHDRAWAL, 250, -50);
            assertSame(TransactionType.WITHDRAWAL, t.type());
            assertEquals(250, t.amountCents());
            assertEquals(-50, t.balanceAfterCents());
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 250, -50), t);
            assertEquals(new Transaction(TransactionType.WITHDRAWAL, 250, -50).hashCode(), t.hashCode());
        }
    }

    // ------------------------------------------------------------------
    // Constants
    // ------------------------------------------------------------------

    @Test
    void constantsHaveDocumentedValues() {
        assertEquals(1_000_000, BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(50_000, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(100_000, BankAccount.MINIMUM_BALANCE_CENTS);
        assertEquals(500, BankAccount.MONTHLY_FEE_CENTS);
    }
}
