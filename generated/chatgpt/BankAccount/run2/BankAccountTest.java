package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final Instant INITIAL_INSTANT =
            Instant.parse("2026-01-15T12:00:00Z");

    private Clock clock;
    private BankAccount account;

    @BeforeEach
    void setUp() {
        clock = Clock.fixed(INITIAL_INSTANT, ZoneOffset.UTC);
        account = new BankAccount("account-1", 1_000, clock);
    }

    private Clock clockOn(String date) {
        return Clock.fixed(
                LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC),
                ZoneOffset.UTC
        );
    }

    private BankAccount accountWithBalance(String id, long overdraft, long balance) {
        BankAccount result = new BankAccount(id, overdraft, clock);
        if (balance > 0) {
            result.deposit(balance);
        }
        return result;
    }

    @Test
    void constructorInitializesAccount() {
        assertEquals("account-1", account.id());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertEquals(1_000, account.overdraftLimitCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
        assertTrue(account.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t", "\n"})
    void constructorRejectsBlankIds(String id) {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount(id, 0, clock));
    }

    @Test
    void constructorRejectsNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount(null, 0, clock));
    }

    @Test
    void constructorRejectsNegativeOverdraftLimit() {
        assertThrows(IllegalArgumentException.class,
                () -> new BankAccount("valid", -1, clock));
    }

    @Test
    void constructorRejectsNullClock() {
        assertThrows(NullPointerException.class,
                () -> new BankAccount("valid", 0, null));
    }

    @Test
    void constructorAllowsZeroOverdraftLimit() {
        BankAccount result = new BankAccount("zero-limit", 0, clock);

        assertEquals(0, result.overdraftLimitCents());
        assertEquals(0, result.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void depositRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(amount));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositAcceptsMaximumAmount() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);

        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT,
                        BankAccount.MAX_DEPOSIT_CENTS,
                        BankAccount.MAX_DEPOSIT_CENTS),
                account.history().get(0));
    }

    @Test
    void depositRejectsAmountAboveMaximum() {
        assertThrows(IllegalArgumentException.class,
                () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void depositRecordsMultipleBalanceChanges() {
        account.deposit(100);
        account.deposit(250);

        assertEquals(350, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT, 100, 100),
                account.history().get(0));
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.DEPOSIT, 250, 350),
                account.history().get(1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void withdrawRejectsNonPositiveAmounts(long amount) {
        assertThrows(IllegalArgumentException.class,
                () -> account.withdraw(amount));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void withdrawAllowsBalanceToReachOverdraftLimit() {
        account.withdraw(1_000);

        assertEquals(-1_000, account.balanceCents());
        assertEquals(49_000, account.remainingDailyLimitCents());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.WITHDRAWAL, 1_000, -1_000),
                account.history().get(0));
    }

    @Test
    void withdrawRejectsBalanceBelowOverdraftLimit() {
        BankAccount.InsufficientFundsException exception =
                assertThrows(BankAccount.InsufficientFundsException.class,
                        () -> account.withdraw(1_001));

        assertEquals(1, exception.shortfallCents());
        assertEquals("insufficient funds, short by 1 cents", exception.getMessage());
        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void withdrawRejectsWhenDailyLimitExceeded() {
        account.deposit(100_000);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);

        long balanceBefore = account.balanceCents();
        int historySizeBefore = account.history().size();

        assertThrows(IllegalStateException.class, () -> account.withdraw(1));

        assertEquals(balanceBefore, account.balanceCents());
        assertEquals(historySizeBefore, account.history().size());
        assertEquals(0, account.remainingDailyLimitCents());
    }

    @Test
    void withdrawalCanUseEntireDailyLimitAcrossMultipleOperations() {
        account.deposit(100_000);
        account.withdraw(20_000);
        account.withdraw(30_000);

        assertEquals(50_000, account.remainingDailyLimitCents());
        assertEquals(50_000, account.remainingDailyLimitCents()
                + 50_000 - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(50_000, account.history().get(1).amountCents()
                + account.history().get(2).amountCents());
        assertEquals(50_000, account.history().get(1).amountCents()
                + account.history().get(2).amountCents());
        assertEquals(50_000, account.balanceCents());
    }

    @Test
    void remainingDailyLimitDecreasesAfterWithdrawal() {
        account.deposit(100_000);
        account.withdraw(12_345);

        assertEquals(37_655, account.remainingDailyLimitCents());
    }

    @Test
    void dailyWithdrawalLimitResetsOnNextCalendarDay() {
        BankAccount firstDay = new BankAccount("daily", 100_000,
                clockOn("2026-01-15"));
        firstDay.deposit(200_000);
        firstDay.withdraw(50_000);

        assertEquals(0, firstDay.remainingDailyLimitCents());

        BankAccount nextDay = new BankAccount("daily-next-day", 100_000,
                clockOn("2026-01-16"));
        nextDay.deposit(200_000);
        nextDay.withdraw(50_000);

        assertEquals(0, nextDay.remainingDailyLimitCents());
        assertEquals(150_000, nextDay.balanceCents());
    }

    @Test
    void sameAccountCannotReceiveTransferFromItself() {
        account.deposit(1_000);

        assertThrows(IllegalArgumentException.class,
                () -> account.transferTo(account, 100));

        assertEquals(1_000, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void transferRejectsNullTarget() {
        assertThrows(NullPointerException.class,
                () -> account.transferTo(null, 100));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void transferRejectsNonPositiveAmounts(long amount) {
        BankAccount target = new BankAccount("target", 0, clock);

        assertThrows(IllegalArgumentException.class,
                () -> account.transferTo(target, amount));

        assertEquals(0, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertTrue(account.history().isEmpty());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void successfulTransferUpdatesBothAccountsAndHistory() {
        account.deposit(1_000);
        BankAccount target = new BankAccount("target", 0, clock);

        account.transferTo(target, 400);

        assertEquals(600, account.balanceCents());
        assertEquals(400, target.balanceCents());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.TRANSFER_OUT, 400, 600),
                account.history().get(1));
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.TRANSFER_IN, 400, 400),
                target.history().get(0));
        assertEquals(49_600, account.remainingDailyLimitCents());
    }

    @Test
    void failedTransferDueToInsufficientFundsIsAtomic() {
        BankAccount target = new BankAccount("target", 0, clock);
        account.deposit(100);

        long sourceBalance = account.balanceCents();
        long targetBalance = target.balanceCents();
        int sourceHistorySize = account.history().size();
        int targetHistorySize = target.history().size();

        assertThrows(BankAccount.InsufficientFundsException.class,
                () -> account.transferTo(target, 1_101));

        assertEquals(sourceBalance, account.balanceCents());
        assertEquals(targetBalance, target.balanceCents());
        assertEquals(sourceHistorySize, account.history().size());
        assertEquals(targetHistorySize, target.history().size());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
    }

    @Test
    void failedTransferDueToDailyLimitIsAtomic() {
        BankAccount target = new BankAccount("target", 0, clock);
        account.deposit(100_000);
        account.withdraw(49_900);

        long sourceBalance = account.balanceCents();
        long targetBalance = target.balanceCents();
        int sourceHistorySize = account.history().size();

        assertThrows(IllegalStateException.class,
                () -> account.transferTo(target, 101));

        assertEquals(sourceBalance, account.balanceCents());
        assertEquals(targetBalance, target.balanceCents());
        assertEquals(sourceHistorySize, account.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void failedTransferToClosedTargetIsAtomic() {
        BankAccount target = new BankAccount("target", 0, clock);
        target.close();
        account.deposit(1_000);

        long sourceBalance = account.balanceCents();
        int sourceHistorySize = account.history().size();

        assertThrows(IllegalStateException.class,
                () -> account.transferTo(target, 100));

        assertEquals(sourceBalance, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(sourceHistorySize, account.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transferRejectsClosedSource() {
        BankAccount source = new BankAccount("source", 0, clock);
        BankAccount target = new BankAccount("target", 0, clock);
        source.close();

        assertThrows(IllegalStateException.class,
                () -> source.transferTo(target, 1));

        assertEquals(0, source.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transferRejectsFrozenSource() {
        BankAccount target = new BankAccount("target", 0, clock);
        account.deposit(1_000);
        account.freeze();

        assertThrows(IllegalStateException.class,
                () -> account.transferTo(target, 100));

        assertEquals(1_000, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void applyMonthlyFeeChargesWhenBalanceIsBelowMinimum() {
        account.deposit(1_000);
        account.applyMonthlyFee();

        assertEquals(500, account.balanceCents());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.FEE, 500, 500),
                account.history().get(1));
    }

    @Test
    void applyMonthlyFeeDoesNotChargeAtMinimumBalance() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void applyMonthlyFeeDoesNotChargeAboveMinimumBalance() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
        account.applyMonthlyFee();

        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1,
                account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void applyMonthlyFeeCanTakeBalanceBelowOverdraftLimit() {
        account.applyMonthlyFee();

        assertEquals(-500, account.balanceCents());
        assertEquals(new BankAccount.Transaction(
                        BankAccount.TransactionType.FEE, 500, -500),
                account.history().get(0));
    }

    @Test
    void monthlyFeeDoesNotCountTowardDailyWithdrawalLimit() {
        account.deposit(100_000);
        account.applyMonthlyFee();

        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                account.remainingDailyLimitCents());
    }

    @Test
    void monthlyFeeCanBeAppliedRepeatedly() {
        account.applyMonthlyFee();
        account.applyMonthlyFee();

        assertEquals(-1_000, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(-500, account.history().get(0).balanceAfterCents());
        assertEquals(-1_000, account.history().get(1).balanceAfterCents());
    }

    @Test
    void freezeChangesActiveAccountToFrozen() {
        account.freeze();

        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezingAlreadyFrozenAccountFails() {
        account.freeze();

        assertThrows(IllegalStateException.class, account::freeze);
        assertEquals(BankAccount.Status.FROZEN, account.status());
    }

    @Test
    void freezingClosedAccountFails() {
        account.close();

        assertThrows(IllegalStateException.class, account::freeze);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void unfreezeChangesFrozenAccountToActive() {
        account.freeze();
        account.unfreeze();

        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeActiveAccountFails() {
        assertThrows(IllegalStateException.class, account::unfreeze);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void unfreezeClosedAccountFails() {
        account.close();

        assertThrows(IllegalStateException.class, account::unfreeze);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void frozenAccountAllowsDeposit() {
        account.freeze();
        account.deposit(500);

        assertEquals(500, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertEquals(1, account.history().size());
    }

    @Test
    void frozenAccountRejectsWithdrawal() {
        account.deposit(1_000);
        account.freeze();

        assertThrows(IllegalStateException.class, () -> account.withdraw(100));

        assertEquals(1_000, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void frozenAccountCanReceiveTransfer() {
        BankAccount source = new BankAccount("source", 0, clock);
        source.deposit(1_000);
        account.freeze();

        source.transferTo(account, 400);

        assertEquals(600, source.balanceCents());
        assertEquals(400, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN,
                account.history().get(0).type());
    }

    @Test
    void frozenAccountCanApplyMonthlyFee() {
        account.freeze();
        account.applyMonthlyFee();

        assertEquals(-500, account.balanceCents());
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertEquals(1, account.history().size());
    }

    @Test
    void closeRequiresZeroBalance() {
        account.deposit(1);

        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.ACTIVE, account.status());
    }

    @Test
    void closeWorksWithZeroBalanceFromActiveStatus() {
        account.close();

        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closeWorksWithZeroBalanceFromFrozenStatus() {
        account.freeze();
        account.close();

        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closingAlreadyClosedAccountFails() {
        account.close();

        assertThrows(IllegalStateException.class, account::close);
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void closedAccountRejectsDeposit() {
        account.close();

        assertThrows(IllegalStateException.class, () -> account.deposit(1));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void closedAccountRejectsWithdrawal() {
        account.close();

        assertThrows(IllegalStateException.class, () -> account.withdraw(1));

        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void monthlyFeeIsIgnoredForClosedAccount() {
        account.close();
        account.applyMonthlyFee();

        assertEquals(0, account.balanceCents());
        assertEquals(BankAccount.Status.CLOSED, account.status());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void historyIsUnmodifiable() {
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
    void historyPreservesOldestFirstOrder() {
        account.deposit(100);
        account.withdraw(50);
        account.applyMonthlyFee();

        List<BankAccount.Transaction> history = account.history();

        assertEquals(3, history.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, history.get(0).type());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, history.get(1).type());
        assertEquals(BankAccount.TransactionType.FEE, history.get(2).type());
        assertEquals(100, history.get(0).balanceAfterCents());
        assertEquals(50, history.get(1).balanceAfterCents());
        assertEquals(-450, history.get(2).balanceAfterCents());
    }

    @Test
    void failedOperationsDoNotChangeHistoryOrBalance() {
        account.deposit(100);
        List<BankAccount.Transaction> originalHistory = List.copyOf(account.history());
        long originalBalance = account.balanceCents();

        assertThrows(IllegalArgumentException.class, () -> account.deposit(0));
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(-10));
        assertThrows(BankAccount.InsufficientFundsException.class,
                () -> account.withdraw(1_101));

        assertEquals(originalBalance, account.balanceCents());
        assertEquals(originalHistory, account.history());
    }

    @Test
    void depositDoesNotResetDailyWithdrawalUsage() {
        account.deposit(100_000);
        account.withdraw(30_000);
        account.deposit(500);

        assertEquals(20_000, account.remainingDailyLimitCents());
    }

    @Test
    void feeCanCauseSubsequentWithdrawalToFailForInsufficientFunds() {
        account.applyMonthlyFee();

        BankAccount.InsufficientFundsException exception =
                assertThrows(BankAccount.InsufficientFundsException.class,
                        () -> account.withdraw(501));

        assertEquals(1, exception.shortfallCents());
        assertEquals(-500, account.balanceCents());
        assertEquals(1, account.history().size());
    }
}
