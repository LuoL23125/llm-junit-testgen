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

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(Instant.parse("2024-01-15T10:00:00Z"), ZoneOffset.UTC);
    private static final String ID = "acc-1";
    private static final long OVERDRAFT = 500;

    private BankAccount account;
    private BankAccount target;

    @BeforeEach
    void setUp() {
        account = new BankAccount(ID, OVERDRAFT, FIXED_CLOCK);
        target = new BankAccount("acc-2", 0, FIXED_CLOCK);
    }

    // ------------------------------------------------------------
    // Constructor
    // ------------------------------------------------------------

    @Test
    void constructorRejectsBlankId() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, FIXED_CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("", 0, FIXED_CLOCK));
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("   ", 0, FIXED_CLOCK));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(ID, -1, FIXED_CLOCK));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount(ID, 0, null));
    }

    @Test
    void constructorInitializesFields() {
        assertEquals(ID, account.id());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(OVERDRAFT, account.overdraftLimitCents());
        assertTrue(account.history().isEmpty());
    }

    // ------------------------------------------------------------
    // Deposit
    // ------------------------------------------------------------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        account.deposit(1000);
        assertEquals(1000, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(1, history.size());
        BankAccount.Transaction tx = history.get(0);
        assertEquals(BankAccount.TransactionType.DEPOSIT, tx.type());
        assertEquals(1000, tx.amountCents());
        assertEquals(1000, tx.balanceAfterCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void depositRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
    }

    @Test
    void depositRejectsAmountOverMax() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
    }

    @Test
    void depositAllowedWhenFrozen() {
        account.freeze();
        account.deposit(1000);
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void depositRejectedWhenClosed() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(1000));
    }

    // ------------------------------------------------------------
    // Withdraw
    // ------------------------------------------------------------

    @Test
    void withdrawDecreasesBalanceAndRecordsHistory() {
        account.deposit(1000);
        account.withdraw(300);
        assertEquals(700, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(2, history.size());
        BankAccount.Transaction tx = history.get(1);
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, tx.type());
        assertEquals(300, tx.amountCents());
        assertEquals(700, tx.balanceAfterCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void withdrawRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
    }

    @Test
    void withdrawAllowsOverdraftDownToLimit() {
        account.deposit(1000);
        account.withdraw(1500); // overdraft 500 -> balance -500
        assertEquals(-500, account.balanceCents());
    }

    @Test
    void withdrawBelowOverdraftThrowsInsufficientFunds() {
        account.deposit(1000);
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class,
                () -> account.withdraw(1501));
        assertEquals(1, ex.shortfallCents());
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdrawRejectedWhenFrozen() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    @Test
    void withdrawRejectedWhenClosed() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    @Test
    void withdrawRespectsDailyLimit() {
        account.deposit(100_000);
        account.withdraw(30_000);
        account.withdraw(20_000);
        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        assertEquals(50_000, account.balanceCents());
    }

    @Test
    void remainingDailyLimitCentsReflectsWithdrawals() {
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
        account.deposit(100_000);
        account.withdraw(20_000);
        assertEquals(30_000, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitResetsWhenDateChanges() {
        MutableClock clock = new MutableClock(Instant.parse("2024-01-15T10:00:00Z"), ZoneOffset.UTC);
        BankAccount acc = new BankAccount(ID, OVERDRAFT, clock);
        acc.deposit(100_000);
        acc.withdraw(50_000);
        assertEquals(0, acc.remainingDailyLimitCents());
        clock.setInstant(Instant.parse("2024-01-16T10:00:00Z"));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
        acc.withdraw(50_000);
        assertEquals(0, acc.remainingDailyLimitCents());
    }

    // ------------------------------------------------------------
    // Transfer
    // ------------------------------------------------------------

    @Test
    void transferToMovesMoneyAndRecordsHistory() {
        account.deposit(1000);
        account.transferTo(target, 400);
        assertEquals(600, account.balanceCents());
        assertEquals(400, target.balanceCents());
        List<BankAccount.Transaction> sourceHistory = account.history();
        assertEquals(2, sourceHistory.size());
        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, sourceHistory.get(1).type());
        List<BankAccount.Transaction> targetHistory = target.history();
        assertEquals(1, targetHistory.size());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN, targetHistory.get(0).type());
    }

    @Test
    void transferToRejectsSelf() {
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 100));
    }

    @Test
    void transferToRejectsNullTarget() {
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 100));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void transferToRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, amount));
    }

    @Test
    void transferToFailsAtomicallyWhenSourceInsufficient() {
        account.deposit(100);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> account.transferTo(target, 200));
        assertEquals(100, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size()); // only deposit
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferToFailsAtomicallyWhenTargetClosed() {
        target.close();
        account.deposit(1000);
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
        assertEquals(1000, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void transferToRejectedWhenSourceFrozen() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 100));
    }

    @Test
    void transferToAllowedWhenTargetFrozen() {
        target.freeze();
        account.deposit(1000);
        account.transferTo(target, 400);
        assertEquals(600, account.balanceCents());
        assertEquals(400, target.balanceCents());
    }

    @Test
    void transferToRespectsDailyLimit() {
        account.deposit(100_000);
        account.transferTo(target, 50_000);
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1));
    }

    // ------------------------------------------------------------
    // Status transitions
    // ------------------------------------------------------------

    @Test
    void freezeUnfreezeCloseStatusTransitions() {
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        account.freeze();
        assertEquals(BankAccount.Status.FROZEN, account.status());
        account.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        account.freeze();
        account.close(); // frozen, balance zero
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void freezeRejectsNonActive() {
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.freeze());
    }

    @Test
    void unfreezeRejectsNonFrozen() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    @Test
    void closeRejectsNonZeroBalance() {
        account.deposit(100);
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void closeFromFrozenAllowed() {
        account.freeze();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeRejectsAlreadyClosed() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void operationsRejectedOnClosedAccount() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(1));
        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1));
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    // ------------------------------------------------------------
    // Monthly fee
    // ------------------------------------------------------------

    @Test
    void applyMonthlyFeeChargesWhenBelowMinimum() {
        account.deposit(99_999);
        account.applyMonthlyFee();
        assertEquals(99_499, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(2, history.size());
        BankAccount.Transaction tx = history.get(1);
        assertEquals(BankAccount.TransactionType.FEE, tx.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, tx.amountCents());
        assertEquals(99_499, tx.balanceAfterCents());
    }

    @Test
    void applyMonthlyFeeDoesNotChargeAtMinimum() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void applyMonthlyFeeCanTakeBalanceBelowOverdraft() {
        BankAccount acc = new BankAccount(ID, 0, FIXED_CLOCK);
        acc.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
    }

    @Test
    void applyMonthlyFeeIgnoredWhenClosed() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void applyMonthlyFeeWorksWhenFrozen() {
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(-BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    // ------------------------------------------------------------
    // History
    // ------------------------------------------------------------

    @Test
    void historyIsUnmodifiable() {
        account.deposit(100);
        assertThrows(UnsupportedOperationException.class, () ->
                account.history().add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1, 1)));
    }

    // ------------------------------------------------------------
    // Helper clock
    // ------------------------------------------------------------

    private static final class MutableClock extends Clock {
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
}
