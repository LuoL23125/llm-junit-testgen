package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BankAccountTest {

    private static final String DEFAULT_ID = "ACC-001";
    private static final long DEFAULT_OVERDRAFT = 10_000L; // $100 overdraft
    private static final ZoneId UTC_ZONE = ZoneId.of("UTC");
    private static final Instant DAY_1_INSTANT = Instant.parse("2026-03-01T10:00:00Z");
    private static final Instant DAY_2_INSTANT = Instant.parse("2026-03-02T10:00:00Z");

    private MutableClock clock;
    private BankAccount account;

    private static class MutableClock extends Clock {
        private Instant currentInstant;
        private final ZoneId zone;

        MutableClock(Instant initialInstant, ZoneId zone) {
            this.currentInstant = initialInstant;
            this.zone = zone;
        }

        void setInstant(Instant nextInstant) {
            this.currentInstant = nextInstant;
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(currentInstant, zone);
        }

        @Override
        public Instant instant() {
            return currentInstant;
        }
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(DAY_1_INSTANT, UTC_ZONE);
        account = new BankAccount(DEFAULT_ID, DEFAULT_OVERDRAFT, clock);
    }

    @Nested
    @DisplayName("Constructor and Initial State Tests")
    class ConstructorTests {

        @Test
        @DisplayName("Valid initialization with custom clock sets initial state properly")
        void testValidInitializationWithClock() {
            assertAll(
                    () -> assertEquals(DEFAULT_ID, account.id()),
                    () -> assertEquals(0L, account.balanceCents()),
                    () -> assertEquals(DEFAULT_OVERDRAFT, account.overdraftLimitCents()),
                    () -> assertEquals(BankAccount.Status.ACTIVE, account.status()),
                    () -> assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents()),
                    () -> assertTrue(account.history().isEmpty())
            );
        }

        @Test
        @DisplayName("Two-argument constructor uses system clock and initializes correctly")
        void testTwoArgConstructor() {
            BankAccount defaultClockAccount = new BankAccount("ACC-DEFAULT", 5_000L);
            assertEquals("ACC-DEFAULT", defaultClockAccount.id());
            assertEquals(5_000L, defaultClockAccount.overdraftLimitCents());
            assertEquals(BankAccount.Status.ACTIVE, defaultClockAccount.status());
            assertEquals(0L, defaultClockAccount.balanceCents());
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "\t\n"})
        @DisplayName("Blank id throws IllegalArgumentException")
        void testBlankIdThrows(String blankId) {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(blankId, 0L, clock));
        }

        @Test
        @DisplayName("Null id throws IllegalArgumentException")
        void testNullIdThrows() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0L, clock));
        }

        @Test
        @DisplayName("Negative overdraft limit throws IllegalArgumentException")
        void testNegativeOverdraftThrows() {
            assertThrows(IllegalArgumentException.class, () -> new BankAccount(DEFAULT_ID, -1L, clock));
        }

        @Test
        @DisplayName("Null clock throws NullPointerException")
        void testNullClockThrows() {
            assertThrows(NullPointerException.class, () -> new BankAccount(DEFAULT_ID, 0L, null));
        }
    }

    @Nested
    @DisplayName("Deposit Tests")
    class DepositTests {

        @Test
        @DisplayName("Valid deposit updates balance and records transaction history")
        void testValidDeposit() {
            account.deposit(50_000L);
            assertEquals(50_000L, account.balanceCents());

            List<BankAccount.Transaction> history = account.history();
            assertEquals(1, history.size());
            BankAccount.Transaction tx = history.get(0);
            assertEquals(BankAccount.TransactionType.DEPOSIT, tx.type());
            assertEquals(50_000L, tx.amountCents());
            assertEquals(50_000L, tx.balanceAfterCents());
        }

        @Test
        @DisplayName("Deposit equal to MAX_DEPOSIT_CENTS succeeds")
        void testMaxDepositSucceeds() {
            account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
            assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        }

        @Test
        @DisplayName("Deposit exceeding MAX_DEPOSIT_CENTS throws IllegalArgumentException")
        void testDepositExceedingMaxThrows() {
            assertThrows(IllegalArgumentException.class, () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
            assertEquals(0L, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -5_000L})
        @DisplayName("Zero or negative deposit throws IllegalArgumentException")
        void testZeroOrNegativeDepositThrows(long amount) {
            assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
        }

        @Test
        @DisplayName("Deposit allowed on FROZEN account")
        void testDepositOnFrozenAccount() {
            account.freeze();
            account.deposit(10_000L);
            assertEquals(10_000L, account.balanceCents());
        }

        @Test
        @DisplayName("Deposit disallowed on CLOSED account")
        void testDepositOnClosedAccountThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.deposit(10_000L));
        }
    }

    @Nested
    @DisplayName("Withdrawal Tests")
    class WithdrawalTests {

        @Test
        @DisplayName("Valid withdrawal debits balance, records history, and decrements daily limit")
        void testSuccessfulWithdrawal() {
            account.deposit(30_000L);
            account.withdraw(10_000L);

            assertEquals(20_000L, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 10_000L, account.remainingDailyLimitCents());

            List<BankAccount.Transaction> history = account.history();
            assertEquals(2, history.size());
            BankAccount.Transaction withdrawTx = history.get(1);
            assertEquals(BankAccount.TransactionType.WITHDRAWAL, withdrawTx.type());
            assertEquals(10_000L, withdrawTx.amountCents());
            assertEquals(20_000L, withdrawTx.balanceAfterCents());
        }

        @Test
        @DisplayName("Withdrawal down to exact negative overdraft limit succeeds")
        void testWithdrawalToExactOverdraftLimit() {
            account.withdraw(DEFAULT_OVERDRAFT);
            assertEquals(-DEFAULT_OVERDRAFT, account.balanceCents());
        }

        @Test
        @DisplayName("Withdrawal exceeding overdraft limit throws InsufficientFundsException with exact shortfall")
        void testWithdrawalExceedingOverdraftThrows() {
            BankAccount.InsufficientFundsException ex = assertThrows(
                    BankAccount.InsufficientFundsException.class,
                    () -> account.withdraw(DEFAULT_OVERDRAFT + 500L)
            );
            assertEquals(500L, ex.shortfallCents());
            assertTrue(ex.getMessage().contains("500"));
            assertEquals(0L, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        }

        @Test
        @DisplayName("Withdrawal exceeding daily limit throws IllegalStateException without mutating state")
        void testExceedingDailyLimitThrows() {
            account.deposit(200_000L);
            account.withdraw(30_000L);

            IllegalStateException ex = assertThrows(
                    IllegalStateException.class,
                    () -> account.withdraw(20_001L) // 30,000 + 20,001 = 50,001 > 50,000
            );
            assertNotNull(ex);
            assertEquals(170_000L, account.balanceCents());
            assertEquals(20_000L, account.remainingDailyLimitCents());
        }

        @Test
        @DisplayName("Daily withdrawal limit resets when calendar day changes")
        void testDailyLimitResetsOnNextDay() {
            account.deposit(200_000L);
            account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
            assertEquals(0L, account.remainingDailyLimitCents());

            // Advance date by 1 day
            clock.setInstant(DAY_2_INSTANT);

            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
            account.withdraw(15_000L);
            assertEquals(account.balanceCents(), 200_000L - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 15_000L);
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 15_000L, account.remainingDailyLimitCents());
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -10_000L})
        @DisplayName("Zero or negative withdrawal amount throws IllegalArgumentException")
        void testZeroOrNegativeWithdrawalThrows(long amount) {
            assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
        }

        @Test
        @DisplayName("Withdrawal disallowed on FROZEN account")
        void testWithdrawOnFrozenThrows() {
            account.deposit(20_000L);
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.withdraw(5_000L));
            assertEquals(20_000L, account.balanceCents());
        }

        @Test
        @DisplayName("Withdrawal disallowed on CLOSED account")
        void testWithdrawOnClosedThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.withdraw(5_000L));
        }
    }

    @Nested
    @DisplayName("Transfer Tests")
    class TransferTests {

        private BankAccount targetAccount;

        @BeforeEach
        void initTarget() {
            targetAccount = new BankAccount("ACC-002", 0L, clock);
        }

        @Test
        @DisplayName("Valid transfer adjusts both balances and records respective history entries")
        void testSuccessfulTransfer() {
            account.deposit(40_000L);
            account.transferTo(targetAccount, 15_000L);

            assertEquals(25_000L, account.balanceCents());
            assertEquals(15_000L, targetAccount.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 15_000L, account.remainingDailyLimitCents());

            List<BankAccount.Transaction> senderHistory = account.history();
            BankAccount.Transaction outTx = senderHistory.get(senderHistory.size() - 1);
            assertEquals(BankAccount.TransactionType.TRANSFER_OUT, outTx.type());
            assertEquals(15_000L, outTx.amountCents());
            assertEquals(25_000L, outTx.balanceAfterCents());

            List<BankAccount.Transaction> targetHistory = targetAccount.history();
            assertEquals(1, targetHistory.size());
            BankAccount.Transaction inTx = targetHistory.get(0);
            assertEquals(BankAccount.TransactionType.TRANSFER_IN, inTx.type());
            assertEquals(15_000L, inTx.amountCents());
            assertEquals(15_000L, inTx.balanceAfterCents());
        }

        @Test
        @DisplayName("Transfer to null throws NullPointerException")
        void testTransferToNullThrows() {
            assertThrows(NullPointerException.class, () -> account.transferTo(null, 5_000L));
        }

        @Test
        @DisplayName("Transfer to self throws IllegalArgumentException")
        void testTransferToSelfThrows() {
            assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 5_000L));
        }

        @ParameterizedTest
        @ValueSource(longs = {0L, -1L, -1_000L})
        @DisplayName("Transfer with zero or negative amount throws IllegalArgumentException")
        void testTransferInvalidAmountThrows(long amount) {
            assertThrows(IllegalArgumentException.class, () -> account.transferTo(targetAccount, amount));
        }

        @Test
        @DisplayName("Transfer is atomic: if target is closed, sender is not debited")
        void testAtomicTransferWhenTargetClosed() {
            account.deposit(20_000L);
            targetAccount.close();

            assertThrows(IllegalStateException.class, () -> account.transferTo(targetAccount, 5_000L));
            assertEquals(20_000L, account.balanceCents());
            assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
            assertEquals(1, account.history().size());
            assertTrue(targetAccount.history().isEmpty());
        }

        @Test
        @DisplayName("Transfer to FROZEN target succeeds (frozen accounts can receive)")
        void testTransferToFrozenTargetSucceeds() {
            account.deposit(20_000L);
            targetAccount.freeze();

            account.transferTo(targetAccount, 5_000L);
            assertEquals(15_000L, account.balanceCents());
            assertEquals(5_000L, targetAccount.balanceCents());
        }

        @Test
        @DisplayName("Transfer from FROZEN sender throws IllegalStateException")
        void testTransferFromFrozenSenderThrows() {
            account.deposit(20_000L);
            account.freeze();

            assertThrows(IllegalStateException.class, () -> account.transferTo(targetAccount, 5_000L));
            assertEquals(20_000L, account.balanceCents());
            assertEquals(0L, targetAccount.balanceCents());
        }
    }

    @Nested
    @DisplayName("Monthly Fee Tests")
    class MonthlyFeeTests {

        @Test
        @DisplayName("Fee applied when balance is strictly below MINIMUM_BALANCE_CENTS")
        void testFeeAppliedBelowMinimum() {
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
            account.applyMonthlyFee();

            long expectedBalance = (BankAccount.MINIMUM_BALANCE_CENTS - 1) - BankAccount.MONTHLY_FEE_CENTS;
            assertEquals(expectedBalance, account.balanceCents());

            List<BankAccount.Transaction> history = account.history();
            assertEquals(2, history.size());
            BankAccount.Transaction feeTx = history.get(1);
            assertEquals(BankAccount.TransactionType.FEE, feeTx.type());
            assertEquals(BankAccount.MONTHLY_FEE_CENTS, feeTx.amountCents());
            assertEquals(expectedBalance, feeTx.balanceAfterCents());
        }

        @Test
        @DisplayName("Fee not applied when balance is equal to or greater than MINIMUM_BALANCE_CENTS")
        void testFeeNotAppliedAtOrAboveMinimum() {
            account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
            account.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
            assertEquals(1, account.history().size());

            account.deposit(5_000L);
            account.applyMonthlyFee();
            assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 5_000L, account.balanceCents());
            assertEquals(2, account.history().size());
        }

        @Test
        @DisplayName("Fee applies even if balance drops beyond overdraft limit and does not affect daily limit")
        void testFeeCanExceedOverdraftAndBypassesDailyLimit() {
            account.withdraw(DEFAULT_OVERDRAFT);
            assertEquals(-DEFAULT_OVERDRAFT, account.balanceCents());
            long remainingLimitBefore = account.remainingDailyLimitCents();

            account.applyMonthlyFee();
            assertEquals(-DEFAULT_OVERDRAFT - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
            assertEquals(remainingLimitBefore, account.remainingDailyLimitCents());
        }

        @Test
        @DisplayName("Fee applied to FROZEN account when balance is below minimum")
        void testFeeAppliedToFrozenAccount() {
            account.freeze();
            account.applyMonthlyFee();
            assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        }

        @Test
        @DisplayName("Fee ignored on CLOSED account")
        void testFeeIgnoredOnClosedAccount() {
            account.close();
            account.applyMonthlyFee();
            assertEquals(0L, account.balanceCents());
            assertTrue(account.history().isEmpty());
        }
    }

    @Nested
    @DisplayName("Status Lifecycle Tests")
    class StatusLifecycleTests {

        @Test
        @DisplayName("Freeze and unfreeze transitions work as expected")
        void testFreezeAndUnfreeze() {
            account.freeze();
            assertEquals(BankAccount.Status.FROZEN, account.status());

            account.unfreeze();
            assertEquals(BankAccount.Status.ACTIVE, account.status());
        }

        @Test
        @DisplayName("Freezing a FROZEN or CLOSED account throws IllegalStateException")
        void testInvalidFreezeThrows() {
            account.freeze();
            assertThrows(IllegalStateException.class, () -> account.freeze());

            account.unfreeze();
            account.close();
            assertThrows(IllegalStateException.class, () -> account.freeze());
        }

        @Test
        @DisplayName("Unfreezing an ACTIVE or CLOSED account throws IllegalStateException")
        void testInvalidUnfreezeThrows() {
            assertThrows(IllegalStateException.class, () -> account.unfreeze());

            account.close();
            assertThrows(IllegalStateException.class, () -> account.unfreeze());
        }

        @Test
        @DisplayName("Closing an account with zero balance succeeds from ACTIVE and FROZEN")
        void testCloseFromActiveAndFrozen() {
            // From ACTIVE
            account.close();
            assertEquals(BankAccount.Status.CLOSED, account.status());

            // From FROZEN
            BankAccount frozenAccount = new BankAccount("ACC-FROZEN", 0L, clock);
            frozenAccount.freeze();
            frozenAccount.close();
            assertEquals(BankAccount.Status.CLOSED, frozenAccount.status());
        }

        @Test
        @DisplayName("Closing an account with non-zero balance throws IllegalStateException")
        void testCloseWithNonZeroBalanceThrows() {
            account.deposit(100L);
            assertThrows(IllegalStateException.class, () -> account.close());
            assertEquals(BankAccount.Status.ACTIVE, account.status());

            account.withdraw(200L);
            assertThrows(IllegalStateException.class, () -> account.close());
            assertEquals(BankAccount.Status.ACTIVE, account.status());
        }

        @Test
        @DisplayName("Closing an already CLOSED account throws IllegalStateException")
        void testCloseAlreadyClosedThrows() {
            account.close();
            assertThrows(IllegalStateException.class, () -> account.close());
        }
    }

    @Nested
    @DisplayName("History Immutability Tests")
    class HistoryImmutabilityTests {

        @Test
        @DisplayName("Returned history list cannot be modified externally")
        void testHistoryListIsUnmodifiable() {
            account.deposit(5_000L);
            List<BankAccount.Transaction> history = account.history();
            assertThrows(UnsupportedOperationException.class, () ->
                    history.add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 100L, 5_100L))
            );
        }
    }
}
