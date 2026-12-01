package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final Instant INITIAL_INSTANT = Instant.parse("2026-01-15T12:00:00Z");

    private static Clock clockAt(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    private static BankAccount account(String id, long overdraftLimit) {
        return new BankAccount(id, overdraftLimit, clockAt("2026-01-15T12:00:00Z"));
    }

    @Test
    void constructorInitializesAccountCorrectly() {
        BankAccount account = account("account-1", 5000);

        assertEquals("account-1", account.id());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(5000, account.overdraftLimitCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void constructorWithSystemClockSucceeds() {
        BankAccount account = new BankAccount("system-clock", 100);

        assertEquals("system-clock", account.id());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "   ", "\t", "\n"})
    void constructorRejectsBlankIds(String id) {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount(id, 0, clockAt("2026-01-15T12:00:00Z")));
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount(null, 0, clockAt("2026-01-15T12:00:00Z")));
    }

    @Test
    void constructorRejectsNegativeOverdraftLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> account("invalid", -1));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new BankAccount("account", 0, null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100, Long.MIN_VALUE})
    void depositRejectsNonPositiveAmounts(long amount) {
        BankAccount account = account("deposit-invalid", 0);

        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositAcceptsOneCent() {
        BankAccount account = account("deposit-one", 0);

        account.deposit(1);

        assertEquals(1, account.balanceCents());
        assertEquals(List.of(new BankAccount.Transaction(
                BankAccount.TransactionType.DEPOSIT, 1, 1)), account.history());
    }

    @Test
    void depositAcceptsMaximumAllowedAmount() {
        BankAccount account = account("deposit-max", 0);

        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);

        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS,
                account.history().get(0).amountCents());
    }

    @Test
    void depositRejectsAmountAboveMaximum() {
        BankAccount account = account("deposit-too-large", 0);

        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositCanBeMadeToFrozenAccount() {
        BankAccount account = account("frozen-deposit", 0);
        account.freeze();

        account.deposit(1000);

        assertEquals(1000, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertEquals(BankAccount.TransactionType.DEPOSIT,
                account.history().get(0).type());
    }

    @Test
    void depositIsRejectedForClosedAccount() {
        BankAccount account = account("closed-deposit", 0);
        account.close();

        assertThrows(IllegalStateException.class, () -> account.deposit(100));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -50, Long.MIN_VALUE})
    void withdrawRejectsNonPositiveAmounts(long amount) {
        BankAccount account = account("withdraw-invalid", 1000);
        account.deposit(500);

        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
        assertEquals(500, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void withdrawRecordsTransactionAndUpdatesBalance() {
        BankAccount account = account("withdraw", 0);
        account.deposit(2000);

        account.withdraw(750);

        assertEquals(1250, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.WITHDRAWAL, 750, 1250),
                account.history().get(1));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 750,
                account.remainingDailyLimitCents());
    }

    @Test
    void withdrawalCanReduceBalanceToExactOverdraftLimit() {
        BankAccount account = account("overdraft-boundary", 1000);
        account.withdraw(1000);

        assertEquals(-1000, account.balanceCents());
        assertEquals(1, account.history().size());
        assertEquals(0, account.remainingDailyLimitCents()
                - (BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1000));
    }

    @Test
    void withdrawalBelowOverdraftLimitThrowsWithCorrectShortfall() {
        BankAccount account = account("overdraft-failure", 100);
        account.deposit(50);

        BankAccount.InsufficientFundsException exception = assertThrows(
                BankAccount.InsufficientFundsException.class,
                () -> account.withdraw(151));

        assertEquals(1, exception.shortfallCents());
        assertEquals("insufficient funds, short by 1 cents", exception.getMessage());
        assertEquals(50, account.balanceCents());
        assertEquals(1, account.history().size());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
    }

    @Test
    void withdrawalCanUseBalanceAndOverdraftTogether() {
        BankAccount account = account("overdraft-use", 500);
        account.deposit(200);

        account.withdraw(700);

        assertEquals(-500, account.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 700,
                account.remainingDailyLimitCents());
    }

    @Test
    void withdrawalRejectsAmountsOverDailyLimit() {
        BankAccount account = account("daily-limit", 100_000);
        account.deposit(100_000);

        assertThrows(IllegalStateException.class,
                () -> account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1));

        assertEquals(100_000, account.balanceCents());
        assertEquals(1, account.history().size());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
    }

    @Test
    void withdrawalsMayReachDailyLimitExactly() {
        BankAccount account = account("daily-limit-exact", 0);
        account.deposit(50_000);

        account.withdraw(20_000);
        account.withdraw(30_000);

        assertEquals(0, account.balanceCents());
        assertEquals(0, account.remainingDailyLimitCents());
        assertEquals(3, account.history().size());
    }

    @Test
    void dailyWithdrawalLimitIncludesEarlierWithdrawals() {
        BankAccount account = account("daily-limit-cumulative", 0);
        account.deposit(100_000);

        account.withdraw(30_000);

        assertThrows(IllegalStateException.class, () -> account.withdraw(20_001));

        assertEquals(70_000, account.balanceCents());
        assertEquals(20_000, account.remainingDailyLimitCents());
        assertEquals(2, account.history().size());
    }

    @Test
    void dailyWithdrawalLimitResetsOnNextCalendarDay() {
        Clock firstDay = clockAt("2026-01-15T23:59:00Z");
        Clock nextDay = clockAt("2026-01-16T00:01:00Z");

        BankAccount account = new BankAccount("daily-reset", 0, firstDay);
        account.deposit(100_000);
        account.withdraw(50_000);

        assertEquals(0, account.remainingDailyLimitCents());

        BankAccount nextDayAccount = new BankAccount("next-day", 0, nextDay);
        nextDayAccount.deposit(100_000);
        nextDayAccount.withdraw(1);

        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1,
                nextDayAccount.remainingDailyLimitCents());

        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
    }

    @Test
    void frozenAccountCannotWithdraw() {
        BankAccount account = account("frozen-withdraw", 0);
        account.deposit(1000);
        account.freeze();

        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        assertEquals(1000, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void closedAccountCannotWithdraw() {
        BankAccount account = account("closed-withdraw", 0);
        account.close();

        assertThrows(IllegalStateException.class, () -> account.withdraw(1));
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void transferMovesFundsAndRecordsBothTransactions() {
        BankAccount source = account("transfer-source", 0);
        BankAccount target = account("transfer-target", 0);
        source.deposit(5000);

        source.transferTo(target, 2000);

        assertEquals(3000, source.balanceCents());
        assertEquals(2000, target.balanceCents());
        assertEquals(2, source.history().size());
        assertEquals(1, target.history().size());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.TRANSFER_OUT, 2000, 3000),
                source.history().get(1));
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.TRANSFER_IN, 2000, 2000),
                target.history().get(0));
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 2000,
                source.remainingDailyLimitCents());
    }

    @Test
    void transferRejectsNullTarget() {
        BankAccount source = account("null-target-source", 0);
        source.deposit(100);

        assertThrows(NullPointerException.class, () -> source.transferTo(null, 10));

        assertEquals(100, source.balanceCents());
        assertEquals(1, source.history().size());
    }

    @Test
    void transferRejectsSameAccount() {
        BankAccount account = account("self-transfer", 0);
        account.deposit(100);

        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 10));

        assertEquals(100, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, Long.MIN_VALUE})
    void transferRejectsNonPositiveAmount(long amount) {
        BankAccount source = account("invalid-transfer-source", 0);
        BankAccount target = account("invalid-transfer-target", 0);
        source.deposit(100);

        assertThrows(IllegalArgumentException.class, () -> source.transferTo(target, amount));

        assertEquals(100, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, source.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferToClosedTargetIsAtomic() {
        BankAccount source = account("atomic-source", 0);
        BankAccount target = account("atomic-target", 0);
        source.deposit(1000);
        target.close();

        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 500));

        assertEquals(1000, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, source.history().size());
        assertTrue(target.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                source.remainingDailyLimitCents());
    }

    @Test
    void transferFromFrozenAccountFailsWithoutChangingEitherAccount() {
        BankAccount source = account("frozen-transfer-source", 0);
        BankAccount target = account("frozen-transfer-target", 0);
        source.deposit(1000);
        source.freeze();

        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 100));

        assertEquals(1000, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, source.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferToFrozenTargetSucceeds() {
        BankAccount source = account("active-transfer-source", 0);
        BankAccount target = account("frozen-transfer-recipient", 0);
        source.deposit(1000);
        target.freeze();

        source.transferTo(target, 400);

        assertEquals(600, source.balanceCents());
        assertEquals(400, target.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, target.status());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN,
                target.history().get(0).type());
    }

    @Test
    void transferFailureDueToInsufficientFundsIsAtomic() {
        BankAccount source = account("insufficient-source", 0);
        BankAccount target = account("insufficient-target", 0);
        source.deposit(100);

        assertThrows(BankAccount.InsufficientFundsException.class,
                () -> source.transferTo(target, 101));

        assertEquals(100, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, source.history().size());
        assertTrue(target.history().isEmpty());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                source.remainingDailyLimitCents());
    }

    @Test
    void transferCannotExceedRemainingDailyLimit() {
        BankAccount source = account("limited-transfer-source", 0);
        BankAccount target = account("limited-transfer-target", 0);
        source.deposit(100_000);
        source.withdraw(40_000);

        assertThrows(IllegalStateException.class, () -> source.transferTo(target, 10_001));

        assertEquals(60_000, source.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(10_000, source.remainingDailyLimitCents());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void monthlyFeeIsChargedBelowMinimumBalance() {
        BankAccount account = account("fee-below-minimum", 0);
        account.deposit(1000);

        account.applyMonthlyFee();

        assertEquals(500, account.balanceCents());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.FEE, 500, 500),
                account.history().get(1));
    }

    @Test
    void monthlyFeeIsNotChargedAtMinimumBalance() {
        BankAccount account = account("fee-at-minimum", 0);
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);

        account.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFeeIsNotChargedAboveMinimumBalance() {
        BankAccount account = account("fee-above-minimum", 0);
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);

        account.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFeeCanTakeBalanceBelowOverdraftLimit() {
        BankAccount account = account("fee-overdraft", 0);
        account.applyMonthlyFee();

        assertEquals(-500, account.balanceCents());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.FEE, 500, -500),
                account.history().get(0));
    }

    @Test
    void monthlyFeeDoesNotConsumeDailyWithdrawalLimit() {
        BankAccount account = account("fee-daily-limit", 1000);
        account.deposit(100_000);
        account.withdraw(50_000);

        long remainingBeforeFee = account.remainingDailyLimitCents();
        account.applyMonthlyFee();

        assertEquals(remainingBeforeFee, account.remainingDailyLimitCents());
        assertEquals(49_500, account.balanceCents());
    }

    @Test
    void monthlyFeeCanBeChargedOnFrozenAccount() {
        BankAccount account = account("frozen-fee", 0);
        account.freeze();

        account.applyMonthlyFee();

        assertEquals(-500, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFeeIsIgnoredForClosedAccount() {
        BankAccount account = account("closed-fee", 0);
        account.close();

        account.applyMonthlyFee();

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void freezeChangesActiveStatusToFrozen() {
        BankAccount account = account("freeze", 0);

        account.freeze();

        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezingAlreadyFrozenAccountFails() {
        BankAccount account = account("freeze-twice", 0);
        account.freeze();

        assertThrows(IllegalStateException.class, account::freeze);
        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezingClosedAccountFails() {
        BankAccount account = account("freeze-closed", 0);
        account.close();

        assertThrows(IllegalStateException.class, account::freeze);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void unfreezeChangesFrozenStatusToActive() {
        BankAccount account = account("unfreeze", 0);
        account.freeze();

        account.unfreeze();

        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezingActiveAccountFails() {
        BankAccount account = account("unfreeze-active", 0);

        assertThrows(IllegalStateException.class, account::unfreeze);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezingClosedAccountFails() {
        BankAccount account = account("unfreeze-closed", 0);
        account.close();

        assertThrows(IllegalStateException.class, account::unfreeze);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closingZeroBalanceActiveAccountSucceeds() {
        BankAccount account = account("close-active", 0);

        account.close();

        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closingZeroBalanceFrozenAccountSucceeds() {
        BankAccount account = account("close-frozen", 0);
        account.freeze();

        account.close();

        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closingAccountWithPositiveBalanceFails() {
        BankAccount account = account("close-positive", 0);
        account.deposit(1);

        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(1, account.balanceCents());
    }

    @Test
    void closingAccountWithNegativeBalanceFails() {
        BankAccount account = account("close-negative", 0);
        account.withdraw(1);

        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(-1, account.balanceCents());
    }

    @Test
    void closingAlreadyClosedAccountFails() {
        BankAccount account = account("close-twice", 0);
        account.close();

        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closedAccountCannotChangeStatusAgain() {
        BankAccount account = account("closed-status", 0);
        account.close();

        assertThrows(IllegalStateException.class, account::freeze);
        assertThrows(IllegalStateException.class, account::unfreeze);
        assertThrows(IllegalStateException.class, account::close);

        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void historyIsUnmodifiable() {
        BankAccount account = account("history-unmodifiable", 0);
        account.deposit(100);

        List<BankAccount.Transaction> history = account.history();

        assertThrows(UnsupportedOperationException.class,
                () -> history.add(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT, 1, 101)));
        assertThrows(UnsupportedOperationException.class, history::clear);

        assertEquals(100, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void historyPreservesTransactionOrderAndBalances() {
        BankAccount account = account("history-order", 0);

        account.deposit(1000);
        account.withdraw(200);
        account.deposit(300);
        account.applyMonthlyFee();

        List<BankAccount.Transaction> history = account.history();

        assertEquals(4, history.size());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.DEPOSIT, 1000, 1000), history.get(0));
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.WITHDRAWAL, 200, 800), history.get(1));
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.DEPOSIT, 300, 1100), history.get(2));
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.FEE, 500, 600), history.get(3));
    }

    @Test
    void transactionRecordSupportsValueEquality() {
        BankAccount.Transaction first = new BankAccount.Transaction(
                BankAccount.TransactionType.DEPOSIT, 100, 100);
        BankAccount.Transaction second = new BankAccount.Transaction(
                BankAccount.TransactionType.DEPOSIT, 100, 100);
        BankAccount.Transaction different = new BankAccount.Transaction(
                BankAccount.TransactionType.WITHDRAWAL, 100, 100);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        assertNotEquals(first, different);
    }

    @Test
    void multipleDepositsCanExceedSingleDepositMaximumInTotal() {
        BankAccount account = account("multiple-deposits", 0);

        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);

        assertEquals(2 * BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        assertEquals(2, account.history().size());
    }

    @Test
    void successfulOperationsDoNotChangeStatus() {
        BankAccount account = account("status-stability", 0);

        account.deposit(1000);
        account.withdraw(100);
        account.applyMonthlyFee();

        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void failedWithdrawalDoesNotConsumeDailyLimit() {
        BankAccount account = account("failed-withdrawal-limit", 0);
        account.deposit(100);

        assertThrows(BankAccount.InsufficientFundsException.class,
                () -> account.withdraw(101));

        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());

        account.withdraw(100);

        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 100,
                account.remainingDailyLimitCents());
    }

    @Test
    void remainingDailyLimitIsInitiallyFull() {
        BankAccount account = account("initial-daily-limit", 0);

        assertEquals(50_000, account.remainingDailyLimitCents());
        assertEquals(50_000, account.remainingDailyLimitCents());
    }

    @Test
    void depositDoesNotResetDailyWithdrawalUsageOnSameDay() {
        BankAccount account = account("deposit-daily-usage", 0);
        account.deposit(100_000);
        account.withdraw(30_000);
        account.deposit(1000);

        assertEquals(20_000, account.remainingDailyLimitCents());
    }

    @Test
    void feeBelowMinimumCanBeAppliedRepeatedly() {
        BankAccount account = account("repeated-fees", 0);
        account.deposit(1000);

        account.applyMonthlyFee();
        account.applyMonthlyFee();
        account.applyMonthlyFee();

        assertEquals(-500, account.balanceCents());
        assertEquals(4, account.history().size());
        assertEquals(new BankAccount.Transaction(
                BankAccount.TransactionType.FEE, 500, -500),
                account.history().get(3));
    }
}
