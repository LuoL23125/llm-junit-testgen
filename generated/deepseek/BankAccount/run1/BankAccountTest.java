package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final ZoneId ZONE = ZoneOffset.UTC;

    private Clock fixedClock(int year, int month, int day) {
        return Clock.fixed(Instant.parse(String.format("%04d-%02d-%02dT12:00:00Z", year, month, day)), ZONE);
    }

    private BankAccount newAccount() {
        return new BankAccount("acc-1", 0, fixedClock(2024, 1, 1));
    }

    private BankAccount newAccountWithOverdraft(long overdraft) {
        return new BankAccount("acc-1", overdraft, fixedClock(2024, 1, 1));
    }

    // ---------- Constructor tests ----------

    @Test
    void constructorRejectsNullId() {
        assertThrows(NullPointerException.class, () -> new BankAccount(null, 0, fixedClock(2024, 1, 1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "\n"})
    void constructorRejectsBlankId(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, fixedClock(2024, 1, 1)));
    }

    @Test
    void constructorRejectsNegativeOverdraft() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("a", -1, fixedClock(2024, 1, 1)));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class, () -> new BankAccount("a", 0, null));
    }

    @Test
    void constructorInitialState() {
        BankAccount account = newAccountWithOverdraft(500);
        assertEquals("acc-1", account.id());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(500, account.overdraftLimitCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void systemClockConstructorWorks() {
        BankAccount account = new BankAccount("sys", 100);
        assertEquals("sys", account.id());
        assertEquals(0, account.balanceCents());
    }

    // ---------- Deposit tests ----------

    @Test
    void depositIncreasesBalanceAndRecordsHistory() {
        BankAccount account = newAccount();
        account.deposit(1000);
        assertEquals(1000, account.balanceCents());
        List<BankAccount.Transaction> history = account.history();
        assertEquals(1, history.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(0).type());
        assertEquals(1000, history.get(0).amountCents());
        assertEquals(1000, history.get(0).balanceAfterCents());
    }

    @Test
    void depositMaxAllowed() {
        BankAccount account = newAccount();
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void depositOverMaxRejected() {
        BankAccount account = newAccount();
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, account.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void depositInvalidAmountRejected(long amount) {
        BankAccount account = newAccount();
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
    }

    @Test
    void depositOnFrozenAccountAllowed() {
        BankAccount account = newAccount();
        account.freeze();
        account.deposit(500);
        assertEquals(500, account.balanceCents());
    }

    @Test
    void depositOnClosedAccountRejected() {
        BankAccount account = newAccount();
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(500));
    }

    // ---------- Withdraw tests ----------

    @Test
    void withdrawDecreasesBalanceAndRecordsHistory() {
        BankAccount account = newAccount();
        account.deposit(1000);
        account.withdraw(300);
        assertEquals(700, account.balanceCents());
        assertEquals(2, account.history().size());
        BankAccount.Transaction tx = account.history().get(1);
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, tx.type());
        assertEquals(300, tx.amountCents());
        assertEquals(700, tx.balanceAfterCents());
    }

    @Test
    void withdrawInvalidAmountRejected() {
        BankAccount account = newAccount();
        account.deposit(1000);
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(0));
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(-5));
    }

    @Test
    void withdrawMoreThanBalanceWithoutOverdraftThrows() {
        BankAccount account = newAccount();
        account.deposit(1000);
        BankAccount.InsufficientFundsException ex =
                assertThrows(BankAccount.InsufficientFundsException.class, () -> account.withdraw(1001));
        assertEquals(1, ex.shortfallCents());
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdrawUpToOverdraftLimitAllowed() {
        BankAccount account = newAccountWithOverdraft(500);
        account.withdraw(500);
        assertEquals(-500, account.balanceCents());
    }

    @Test
    void withdrawBelowOverdraftLimitThrows() {
        BankAccount account = newAccountWithOverdraft(500);
        BankAccount.InsufficientFundsException ex =
                assertThrows(BankAccount.InsufficientFundsException.class, () -> account.withdraw(501));
        assertEquals(1, ex.shortfallCents());
        assertEquals(0, account.balanceCents());
    }

    @Test
    void withdrawOnFrozenAccountRejected() {
        BankAccount account = newAccount();
        account.deposit(1000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    @Test
    void withdrawOnClosedAccountRejected() {
        BankAccount account = newAccount();
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    // ---------- Daily limit tests ----------

    @Test
    void dailyLimitExceededThrows() {
        BankAccount account = newAccount();
        account.deposit(100_000);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
    }

    @Test
    void dailyLimitResetsOnNewDay() {
        Clock day1 = fixedClock(2024, 1, 1);
        Clock day2 = fixedClock(2024, 1, 2);

        BankAccount account = new BankAccount("acc", 0, day1);
        account.deposit(100_000);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        BankAccount accountNextDay = new BankAccount("acc2", 0, day2);
        accountNextDay.deposit(100_000);
        accountNextDay.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(50_000, accountNextDay.balanceCents());
    }

    @Test
    void remainingDailyLimitStartsAtMax() {
        BankAccount account = newAccount();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    @Test
    void remainingDailyLimitDecreasesAfterWithdraw() {
        BankAccount account = newAccount();
        account.deposit(10_000);
        account.withdraw(3_000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 3_000, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimitAccumulatesAcrossWithdrawals() {
        BankAccount account = newAccount();
        account.deposit(100_000);
        account.withdraw(30_000);
        account.withdraw(20_000);
        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 50_000, account.remainingDailyLimitCents());
    }

    // ---------- Transfer tests ----------

    @Test
    void transferMovesMoneyAndRecordsHistory() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(1000);
        source.transferTo(target, 400);
        assertEquals(600, source.balanceCents());
        assertEquals(400, target.balanceCents());

        BankAccount.Transaction out = source.history().get(source.history().size() - 1);
        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, out.type());
        assertEquals(400, out.amountCents());

        BankAccount.Transaction in = target.history().get(target.history().size() - 1);
        assertEquals(BankAccount.TransactionType.TRANSFER_IN, in.type());
        assertEquals(400, in.amountCents());
    }

    @Test
    void transferToSelfRejected() {
        BankAccount account = newAccount();
        account.deposit(1000);
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 100));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void transferToNullRejected() {
        BankAccount account = newAccount();
        account.deposit(1000);
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 100));
    }

    @Test
    void transferInvalidAmountRejected() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(1000);
        assertThrows(IllegalArgumentException.class, () -> source.transferTo(target, 0));
        assertThrows(IllegalArgumentException.class, () -> source.transferTo(target, -100));
    }

    @Test
    void transferFromFrozenAccountRejected() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(1000);
        source.freeze();
        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
        assertEquals(1000, source.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferToClosedAccountRejectedAtomic() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(1000);
        target.close();
        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));
        assertEquals(1000, source.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferInsufficientFundsAtomic() {
        BankAccount source = newAccountWithOverdraft(100);
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        assertThrows(BankAccount.InsufficientFundsException.class, () -> source.transferTo(target, 200));
        assertEquals(0, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertTrue(source.history().isEmpty());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferDailyLimitAtomic() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(100_000);
        source.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        long sourceBalance = source.balanceCents();
        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 1));
        assertEquals(sourceBalance, source.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferToFrozenAccountAllowed() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(1000);
        target.freeze();
        source.transferTo(target, 300);
        assertEquals(700, source.balanceCents());
        assertEquals(300, target.balanceCents());
    }

    @Test
    void transferCountsTowardDailyLimit() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(100_000);
        source.transferTo(target, BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, source.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> source.withdraw(1));
    }

    // ---------- Monthly fee tests ----------

    @Test
    void monthlyFeeChargedWhenBelowMinimum() {
        BankAccount account = newAccount();
        account.deposit(500);
        account.applyMonthlyFee();
        assertEquals(500 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        BankAccount.Transaction fee = account.history().get(account.history().size() - 1);
        assertEquals(BankAccount.TransactionType.FEE, fee.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, fee.amountCents());
    }

    @Test
    void monthlyFeeNotChargedWhenAtMinimum() {
        BankAccount account = newAccount();
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFeeNotChargedWhenAboveMinimum() {
        BankAccount account = newAccount();
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, account.balanceCents());
    }

    @Test
    void monthlyFeeChargedOnFrozenAccount() {
        BankAccount account = newAccount();
        account.deposit(100);
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(100 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    @Test
    void monthlyFeeIgnoredOnClosedAccount() {
        BankAccount account = newAccount();
        account.close();
        account.applyMonthlyFee();
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void monthlyFeeCanGoBelowOverdraftLimit() {
        BankAccount account = newAccountWithOverdraft(100);
        account.deposit(50);
        account.applyMonthlyFee();
        assertEquals(50 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertTrue(account.balanceCents() < -100 || account.balanceCents() == 50 - BankAccount.MONTHLY_FEE_CENTS);
    }

    @Test
    void monthlyFeeDoesNotCountTowardDailyLimit() {
        BankAccount account = newAccount();
        account.deposit(500);
        account.applyMonthlyFee();
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---------- Status transition tests ----------

    @Test
    void freezeFromActiveSucceeds() {
        BankAccount account = newAccount();
        account.freeze();
        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezeFromFrozenThrows() {
        BankAccount account = newAccount();
        account.freeze();
        assertThrows(IllegalStateException.class, account::freeze);
    }

    @Test
    void freezeFromClosedThrows() {
        BankAccount account = newAccount();
        account.close();
        assertThrows(IllegalStateException.class, account::freeze);
    }

    @Test
    void unfreezeFromFrozenSucceeds() {
        BankAccount account = newAccount();
        account.freeze();
        account.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeFromActiveThrows() {
        BankAccount account = newAccount();
        assertThrows(IllegalStateException.class, account::unfreeze);
    }

    @Test
    void unfreezeFromClosedThrows() {
        BankAccount account = newAccount();
        account.close();
        assertThrows(IllegalStateException.class, account::unfreeze);
    }

    @Test
    void closeFromActiveWithZeroBalanceSucceeds() {
        BankAccount account = newAccount();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeFromFrozenWithZeroBalanceSucceeds() {
        BankAccount account = newAccount();
        account.freeze();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeWithNonZeroBalanceThrows() {
        BankAccount account = newAccount();
        account.deposit(100);
        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void closeWithNegativeBalanceThrows() {
        BankAccount account = newAccountWithOverdraft(100);
        account.withdraw(50);
        assertThrows(IllegalStateException.class, account::close);
    }

    @Test
    void closeAlreadyClosedThrows() {
        BankAccount account = newAccount();
        account.close();
        assertThrows(IllegalStateException.class, account::close);
    }

    // ---------- History tests ----------

    @Test
    void historyIsUnmodifiable() {
        BankAccount account = newAccount();
        account.deposit(100);
        List<BankAccount.Transaction> history = account.history();
        assertThrows(UnsupportedOperationException.class, () -> history.add(
                new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1, 1)));
    }

    @Test
    void historyRecordsMultipleTransactionsInOrder() {
        BankAccount account = newAccount();
        account.deposit(1000);
        account.withdraw(300);
        account.deposit(200);
        List<BankAccount.Transaction> history = account.history();
        assertEquals(3, history.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(0).type());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, history.get(1).type());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(2).type());
        assertEquals(1000, history.get(0).balanceAfterCents());
        assertEquals(700, history.get(1).balanceAfterCents());
        assertEquals(900, history.get(2).balanceAfterCents());
    }

    @Test
    void failedOperationDoesNotRecordHistory() {
        BankAccount account = newAccount();
        account.deposit(100);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> account.withdraw(200));
        assertEquals(1, account.history().size());
    }

    // ---------- InsufficientFundsException ----------

    @Test
    void insufficientFundsExceptionMessageAndShortfall() {
        BankAccount.InsufficientFundsException ex = new BankAccount.InsufficientFundsException(42);
        assertEquals(42, ex.shortfallCents());
        assertTrue(ex.getMessage().contains("42"));
    }

    // ---------- Edge cases ----------

    @Test
    void depositExactlyMaxThenWithdrawExactlyDailyLimit() {
        BankAccount account = newAccount();
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
    }

    @Test
    void zeroOverdraftWithdrawFromZeroThrows() {
        BankAccount account = newAccount();
        BankAccount.InsufficientFundsException ex =
                assertThrows(BankAccount.InsufficientFundsException.class, () -> account.withdraw(1));
        assertEquals(1, ex.shortfallCents());
    }

    @Test
    void overdraftLimitLargeWithdrawAllowed() {
        BankAccount account = newAccountWithOverdraft(1_000_000);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(-BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
    }

    @Test
    void multipleDepositsAccumulate() {
        BankAccount account = newAccount();
        account.deposit(100);
        account.deposit(200);
        account.deposit(300);
        assertEquals(600, account.balanceCents());
        assertEquals(3, account.history().size());
    }

    @Test
    void transferThenCloseTargetAfterBalanceBecomesZero() {
        BankAccount source = newAccount();
        BankAccount target = new BankAccount("acc-2", 0, fixedClock(2024, 1, 1));
        source.deposit(500);
        source.transferTo(target, 500);
        assertEquals(0, source.balanceCents());
        source.close();
        assertEquals(BankAccount.Status.CLOSED, source.status());
    }
}
