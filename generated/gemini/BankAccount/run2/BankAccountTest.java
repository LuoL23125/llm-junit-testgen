package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BankAccountTest {

    private static final String DEFAULT_ID = "ACC-001";
    private static final long DEFAULT_OVERDRAFT = 10_000L;
    private static final ZoneId UTC = ZoneOffset.UTC;

    private MutableClock clock;
    private BankAccount account;

    /**
     * Controllable Clock implementation using only standard Java time API.
     */
    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        MutableClock(Instant initialInstant, ZoneId zone) {
            this.instant = initialInstant;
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
            return new MutableClock(this.instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-01-01T10:00:00Z"), UTC);
        account = new BankAccount(DEFAULT_ID, DEFAULT_OVERDRAFT, clock);
    }

    // --- Constructor Tests ---

    @Test
    void testConstructorWithDefaultClock() {
        BankAccount defaultClockAccount = new BankAccount("DEF-123", 5_000L);
        assertEquals("DEF-123", defaultClockAccount.id());
        assertEquals(5_000L, defaultClockAccount.overdraftLimitCents());
        assertEquals(0L, defaultClockAccount.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, defaultClockAccount.status());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, defaultClockAccount.remainingDailyLimitCents());
        assertTrue(defaultClockAccount.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "\t\n"})
    void testConstructorThrowsOnBlankId(String blankId) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(blankId, 0L, clock));
    }

    @Test
    void testConstructorThrowsOnNullId() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0L, clock));
    }

    @Test
    void testConstructorThrowsOnNegativeOverdraftLimit() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(DEFAULT_ID, -1L, clock));
    }

    @Test
    void testConstructorThrowsOnNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount(DEFAULT_ID, 0L, null));
    }

    // --- Deposit Tests ---

    @Test
    void testDepositNormal() {
        account.deposit(50_000L);
        assertEquals(50_000L, account.balanceCents());
        assertEquals(1, account.history().size());

        BankAccount.Transaction tx = account.history().get(0);
        assertEquals(BankAccount.TransactionType.DEPOSIT, tx.type());
        assertEquals(50_000L, tx.amountCents());
        assertEquals(50_000L, tx.balanceAfterCents());
    }

    @Test
    void testDepositAtMaxLimit() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void testDepositExceedingMaxLimitThrows() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -1L, -10_000L})
    void testDepositInvalidAmountsThrow(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
    }

    @Test
    void testDepositWhileFrozenAllowed() {
        account.freeze();
        account.deposit(25_000L);
        assertEquals(25_000L, account.balanceCents());
    }

    @Test
    void testDepositWhileClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(1_000L));
    }

    // --- Withdrawal Tests ---

    @Test
    void testWithdrawNormal() {
        account.deposit(40_000L);
        account.withdraw(15_000L);
        assertEquals(25_000L, account.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 15_000L, account.remainingDailyLimitCents());

        assertEquals(2, account.history().size());
        BankAccount.Transaction tx = account.history().get(1);
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, tx.type());
        assertEquals(15_000L, tx.amountCents());
        assertEquals(25_000L, tx.balanceAfterCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -500L})
    void testWithdrawInvalidAmountsThrow(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
    }

    @Test
    void testWithdrawIntoOverdraftExactlyAtLimit() {
        account.deposit(10_000L);
        // Balance = 10,000; overdraft = 10,000; can withdraw up to 20,000
        account.withdraw(20_000L);
        assertEquals(-10_000L, account.balanceCents());
    }

    @Test
    void testWithdrawExceedingOverdraftThrowsInsufficientFundsException() {
        account.deposit(5_000L);
        // Balance = 5,000; limit = 10,000; max withdrawable = 15,000. Trying 17,000 leaves shortfall of 2,000
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class,
                () -> account.withdraw(17_000L)
        );
        assertEquals(2_000L, ex.shortfallCents());
        assertEquals(5_000L, account.balanceCents());
    }

    @Test
    void testWithdrawExceedingDailyLimitThrows() {
        account.deposit(100_000L);
        account.withdraw(30_000L);

        // 30,000 used today. Remaining daily is 20,000. Trying 20,001 fails
        assertThrows(IllegalStateException.class, () -> account.withdraw(20_001L));
        assertEquals(70_000L, account.balanceCents());
    }

    @Test
    void testWithdrawDailyLimitResetsOnNextDay() {
        account.deposit(200_000L);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0L, account.remainingDailyLimitCents());

        // Fast-forward clock to the next day
        clock.setInstant(Instant.parse("2026-01-02T10:00:00Z"));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());

        account.withdraw(10_000L);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 10_000L, account.remainingDailyLimitCents());
    }

    @Test
    void testWithdrawWhileFrozenThrows() {
        account.deposit(10_000L);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(5_000L));
    }

    @Test
    void testWithdrawWhileClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(5_000L));
    }

    // --- Transfer Tests ---

    @Test
    void testTransferToNormal() {
        BankAccount target = new BankAccount("TARGET-001", 5_000L, clock);
        account.deposit(20_000L);

        account.transferTo(target, 8_000L);

        assertEquals(12_000L, account.balanceCents());
        assertEquals(8_000L, target.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 8_000L, account.remainingDailyLimitCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, target.remainingDailyLimitCents());

        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, account.history().get(1).type());
        assertEquals(8_000L, account.history().get(1).amountCents());

        assertEquals(1, target.history().size());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN, target.history().get(0).type());
        assertEquals(8_000L, target.history().get(0).amountCents());
    }

    @Test
    void testTransferToFrozenTargetSucceeds() {
        BankAccount target = new BankAccount("TARGET-002", 5_000L, clock);
        target.freeze();
        account.deposit(10_000L);

        account.transferTo(target, 4_000L);
        assertEquals(6_000L, account.balanceCents());
        assertEquals(4_000L, target.balanceCents());
    }

    @Test
    void testTransferToSelfThrows() {
        account.deposit(10_000L);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 1_000L));
    }

    @Test
    void testTransferToNullTargetThrows() {
        account.deposit(10_000L);
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 1_000L));
    }

    @ParameterizedTest
    @ValueSource(longs = {0L, -50L})
    void testTransferToInvalidAmountThrows(long amount) {
        BankAccount target = new BankAccount("TARGET-003", 5_000L, clock);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, amount));
    }

    @Test
    void testTransferAtomicityWhenTargetIsClosed() {
        BankAccount target = new BankAccount("TARGET-004", 5_000L, clock);
        target.close();
        account.deposit(10_000L);

        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 5_000L));
        assertEquals(10_000L, account.balanceCents());
        assertEquals(0L, target.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void testTransferAtomicityWhenInsufficientFunds() {
        BankAccount target = new BankAccount("TARGET-005", 5_000L, clock);
        // Overdraft limit is 10,000; total available is 10,000; transfer 15,000 fails
        assertThrows(BankAccount.InsufficientFundsException.class, () -> account.transferTo(target, 15_000L));
        assertEquals(0L, account.balanceCents());
        assertEquals(0L, target.balanceCents());
        assertTrue(account.history().isEmpty());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void testTransferAtomicityWhenDailyLimitExceeded() {
        BankAccount target = new BankAccount("TARGET-006", 5_000L, clock);
        account.deposit(100_000L);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1_000L));
        assertEquals(100_000L - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
        assertEquals(0L, target.balanceCents());
    }

    @Test
    void testTransferWhenSourceFrozenThrows() {
        BankAccount target = new BankAccount("TARGET-007", 5_000L, clock);
        account.deposit(10_000L);
        account.freeze();

        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 2_000L));
        assertEquals(10_000L, account.balanceCents());
        assertEquals(0L, target.balanceCents());
    }

    // --- Monthly Fee Tests ---

    @Test
    void testApplyMonthlyFeeWhenBelowMinimumBalance() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS - 1);
        long initialBalance = account.balanceCents();

        account.applyMonthlyFee();
        assertEquals(initialBalance - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertEquals(2, account.history().size());

        BankAccount.Transaction feeTx = account.history().get(1);
        assertEquals(BankAccount.TransactionType.FEE, feeTx.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, feeTx.amountCents());
        assertEquals(initialBalance - BankAccount.MONTHLY_FEE_CENTS, feeTx.balanceAfterCents());
    }

    @Test
    void testApplyMonthlyFeeNotAppliedWhenAtOrAboveMinimumBalance() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void testApplyMonthlyFeeCanExceedOverdraftLimitAndDoesNotAffectDailyLimit() {
        // Zero balance, overdraft 100. Fee is 500, taking balance to -500 (below -100 overdraft limit)
        BankAccount smallOverdraft = new BankAccount("SMALL-OD", 100L, clock);
        smallOverdraft.applyMonthlyFee();

        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, smallOverdraft.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, smallOverdraft.remainingDailyLimitCents());
    }

    @Test
    void testApplyMonthlyFeeWhenFrozenApplies() {
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    @Test
    void testApplyMonthlyFeeWhenClosedIgnored() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0L, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    // --- Status Lifecycle Tests ---

    @Test
    void testFreezeAndUnfreezeLifecycle() {
        assertEquals(BankAccount.Status.ACTIVE, account.status());

        account.freeze();
        assertEquals(BankAccount.Status.FROZEN, account.status());

        account.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void testFreezeWhenNotActiveThrows() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.freeze());
    }

    @Test
    void testUnfreezeWhenNotFrozenThrows() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    @Test
    void testCloseFromActiveWithZeroBalance() {
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void testCloseFromFrozenWithZeroBalance() {
        account.freeze();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void testCloseWithNonZeroBalanceThrows() {
        account.deposit(10_000L);
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void testCloseAlreadyClosedThrows() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void testClosedCannotFreezeOrUnfreeze() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    // --- History Immutability and Accessor Tests ---

    @Test
    void testHistoryIsUnmodifiable() {
        account.deposit(1_000L);
        List<BankAccount.Transaction> history = account.history();
        assertThrows(UnsupportedOperationException.class, () ->
                history.add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1_000L, 2_000L))
        );
    }

    @Test
    void testAccountGetters() {
        assertEquals(DEFAULT_ID, account.id());
        assertEquals(DEFAULT_OVERDRAFT, account.overdraftLimitCents());
        assertNotNull(account.history());
    }
}
