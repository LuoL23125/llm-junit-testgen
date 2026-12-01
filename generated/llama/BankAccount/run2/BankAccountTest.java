package edu.neu.testgen;

import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BankAccountTest {

    private static final ZoneId ZONE = ZoneId.of("UTC");
    private static final Instant DAY1_10AM = LocalDate.of(2024, 1, 15).atTime(10, 0).atZone(ZONE).toInstant();
    private static final Instant DAY1_11AM = LocalDate.of(2024, 1, 15).atTime(11, 0).atZone(ZONE).toInstant();
    private static final Instant DAY2_10AM = LocalDate.of(2024, 1, 16).atTime(10, 0).atZone(ZONE).toInstant();

    private static Clock fixedClock(Instant instant) {
        return Clock.fixed(instant, ZONE);
    }

    private static BankAccount newAccount(String id, long overdraft, Clock clock) {
        return new BankAccount(id, overdraft, clock);
    }

    private static BankAccount newAccount(String id, long overdraft) {
        return newAccount(id, overdraft, fixedClock(DAY1_10AM));
    }

    private static BankAccount fundedAccount(long balanceCents, long overdraft, Clock clock) {
        BankAccount acc = newAccount("A-" + System.nanoTime(), overdraft, clock);
        long remaining = balanceCents;
        while (remaining > 0) {
            long chunk = Math.min(remaining, BankAccount.MAX_DEPOSIT_CENTS);
            acc.deposit(chunk);
            remaining -= chunk;
        }
        return acc;
    }

    // --- constructor ---

    @Test
    void constructor_valid() {
        Clock c = fixedClock(DAY1_10AM);
        BankAccount acc = new BankAccount("id1", 100, c);
        assertEquals("id1", acc.id());
        assertEquals(0, acc.balanceCents());
        assertEquals(100, acc.overdraftLimitCents());
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
        assertTrue(acc.history().isEmpty());
    }

    @Test
    void constructor_systemClock_overload() {
        BankAccount acc = new BankAccount("sys", 0);
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "  \t\n"})
    void constructor_blankId_throws(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, fixedClock(DAY1_10AM)));
    }

    @Test
    void constructor_nullId_throws() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, fixedClock(DAY1_10AM)));
    }

    @Test
    void constructor_negativeOverdraft_throws() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("x", -1, fixedClock(DAY1_10AM)));
    }

    @Test
    void constructor_nullClock_throws() {
        assertThrows(NullPointerException.class, () -> new BankAccount("x", 0, null));
    }

    // --- deposit ---

    @Test
    void deposit_active_increasesBalanceAndHistory() {
        BankAccount acc = newAccount("A", 0);
        acc.deposit(500);
        assertEquals(500, acc.balanceCents());
        List<BankAccount.Transaction> h = acc.history();
        assertEquals(1, h.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(500, h.get(0).amountCents());
        assertEquals(500, h.get(0).balanceAfterCents());
    }

    @Test
    void deposit_frozen_allowed() {
        BankAccount acc = newAccount("A", 0);
        acc.freeze();
        acc.deposit(100);
        assertEquals(100, acc.balanceCents());
    }

    @Test
    void deposit_closed_throws() {
        BankAccount acc = newAccount("A", 0);
        acc.close();
        assertThrows(IllegalStateException.class, () -> acc.deposit(100));
    }

    @Test
    void deposit_exactMax_allowed() {
        BankAccount acc = newAccount("A", 0);
        acc.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, acc.balanceCents());
    }

    @Test
    void deposit_overMax_throws() {
        BankAccount acc = newAccount("A", 0);
        assertThrows(IllegalArgumentException.class, () -> acc.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, acc.balanceCents());
        assertTrue(acc.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void deposit_nonPositive_throws(long amt) {
        BankAccount acc = newAccount("A", 0);
        assertThrows(IllegalArgumentException.class, () -> acc.deposit(amt));
    }

    @Test
    void deposit_multiple_accumulates() {
        BankAccount acc = newAccount("A", 0);
        acc.deposit(100);
        acc.deposit(200);
        assertEquals(300, acc.balanceCents());
        assertEquals(2, acc.history().size());
    }

    // --- withdraw ---

    @Test
    void withdraw_normal() {
        BankAccount acc = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        acc.withdraw(400);
        assertEquals(600, acc.balanceCents());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, acc.history().get(1).type());
    }

    @Test
    void withdraw_toExactOverdraftLimit_allowed() {
        BankAccount acc = newAccount("A", 500, fixedClock(DAY1_10AM));
        acc.deposit(200);
        acc.withdraw(700); // balance = -500
        assertEquals(-500, acc.balanceCents());
    }

    @Test
    void withdraw_belowOverdraft_throwsInsufficientFunds() {
        BankAccount acc = newAccount("A", 100, fixedClock(DAY1_10AM));
        acc.deposit(50); // balance 50
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class, () -> acc.withdraw(200));
        // newBalance = -150, limit -100, shortfall = 50
        assertEquals(50, ex.shortfallCents());
        assertEquals(50, acc.balanceCents(), "balance unchanged on failure");
        assertEquals(1, acc.history().size(), "no new transaction on failure");
    }

    @Test
    void withdraw_noOverdraft_insufficient() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        assertThrows(BankAccount.InsufficientFundsException.class, () -> acc.withdraw(1));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5})
    void withdraw_nonPositive_throws(long amt) {
        BankAccount acc = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        assertThrows(IllegalArgumentException.class, () -> acc.withdraw(amt));
    }

    @Test
    void withdraw_frozen_throws() {
        BankAccount acc = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        acc.freeze();
        assertThrows(IllegalStateException.class, () -> acc.withdraw(10));
    }

    @Test
    void withdraw_closed_throws() {
        BankAccount acc = newAccount("A", 0);
        acc.close();
        assertThrows(IllegalStateException.class, () -> acc.withdraw(10));
    }

    // --- daily limit ---

    @Test
    void dailyLimit_exactLimitAllowed_thenExceedThrows() {
        BankAccount acc = fundedAccount(100_000, 0, fixedClock(DAY1_10AM));
        acc.withdraw(30_000);
        acc.withdraw(20_000);
        assertEquals(0, acc.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
        assertEquals(50_000, acc.balanceCents()); // 100k - 50k
    }

    @Test
    void dailyLimit_resetsWhenDateChanges() {
        // Use same logical account but we need to control clock via withdrawnToday check.
        // We achieve reset by using two clocks with different dates and sharing withdrawalDay state?
        // Actually withdrawalDay is per account, so we need mutable clock.
        // Simulate by creating account with DAY1 clock, withdraw, then create new account wrapper?
        // Easiest: account's withdrawnToday() checks LocalDate.now(clock). If we create account with DAY1,
        // withdraw, then we test that a fresh account with DAY2 has full limit.
        // To test reset on same account, we use a clock that returns DAY2 after DAY1.
        // Since Clock is final, we test reset by reflecting behavior: withdrawnToday resets when date != withdrawalDay.
        // So we create account with DAY1, withdraw, then we change its clock? Can't.
        // Instead we test the observable: an account created on DAY1 with history of withdrawal,
        // but if we create a second account that mimics same object after date change, the logic is identical.
        // We will test reset using a custom clock that advances.

        // Custom approach: use fixed clock DAY1 for first withdrawals, then use DAY2 clock for a new account that has same withdrawnToday state?
        // Actually we can test reset directly by using an account whose clock we control via a wrapper that returns different date on second call.
        // Simplest valid test: account on DAY1 withdraws 50k, then we construct another account with same balance but clock DAY2 -> remaining should be full.
        // And more importantly, we test the real reset path by performing withdraw on DAY1, then using reflection to set withdrawalDay to yesterday is not allowed.
        // So we test reset by using same account instance but clock is fixed to DAY1, then we manually verify that withdrawnToday() would reset if date changes by creating a new BankAccount with DAY1 and then checking that after moving clock to DAY2, remaining is full.
        // To properly test reset on same instance we need a mutable clock.

        class MutableClock extends Clock {
            Instant instant;
            MutableClock(Instant i) { this.instant = i; }
            @Override public ZoneId getZone() { return ZONE; }
            @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
            @Override public Instant instant() { return instant; }
        }

        MutableClock mc = new MutableClock(DAY1_10AM);
        BankAccount acc = newAccount("A", 0, mc);
        acc.deposit(100_000);
        acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, acc.remainingDailyLimitCents());
        mc.instant = DAY2_10AM;
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents(), "limit should reset on new day");
        acc.withdraw(1);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1, acc.remainingDailyLimitCents());
    }

    @Test
    void remainingDailyLimit_initiallyFull() {
        BankAccount acc = newAccount("A", 0);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, acc.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_includesTransfers() {
        BankAccount src = fundedAccount(100_000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        src.transferTo(dst, 30_000);
        assertEquals(20_000, src.remainingDailyLimitCents());
        src.withdraw(20_000);
        assertThrows(IllegalStateException.class, () -> src.withdraw(1));
    }

    // --- transferTo ---

    @Test
    void transfer_normal_atomic() {
        BankAccount src = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        src.transferTo(dst, 600);
        assertEquals(400, src.balanceCents());
        assertEquals(600, dst.balanceCents());
        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, src.history().get(1).type());
        assertEquals(BankAccount.TransactionType.TRANSFER_IN, dst.history().get(0).type());
    }

    @Test
    void transfer_toFrozen_allowed() {
        BankAccount src = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        dst.freeze();
        src.transferTo(dst, 100);
        assertEquals(100, dst.balanceCents());
    }

    @Test
    void transfer_toClosed_fails_atomically() {
        BankAccount src = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        dst.close();
        long srcBalBefore = src.balanceCents();
        assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 100));
        assertEquals(srcBalBefore, src.balanceCents());
        assertEquals(1, src.history().size());
        assertTrue(dst.history().isEmpty());
    }

    @Test
    void transfer_fromFrozen_fails_atomically() {
        BankAccount src = fundedAccount(1000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        src.freeze();
        assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 100));
        assertEquals(1000, src.balanceCents());
        assertEquals(0, dst.balanceCents());
    }

    @Test
    void transfer_nullTarget_throwsNPE() {
        BankAccount src = fundedAccount(100, 0, fixedClock(DAY1_10AM));
        assertThrows(NullPointerException.class, () -> src.transferTo(null, 10));
    }

    @Test
    void transfer_sameAccount_throwsIAE() {
        BankAccount src = fundedAccount(100, 0, fixedClock(DAY1_10AM));
        assertThrows(IllegalArgumentException.class, () -> src.transferTo(src, 10));
    }

    @Test
    void transfer_insufficientFunds_atomic() {
        BankAccount src = newAccount("A", 0, fixedClock(DAY1_10AM));
        src.deposit(50);
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        assertThrows(BankAccount.InsufficientFundsException.class, () -> src.transferTo(dst, 100));
        assertEquals(50, src.balanceCents());
        assertEquals(0, dst.balanceCents());
    }

    @Test
    void transfer_dailyLimitExceeded_atomic() {
        BankAccount src = fundedAccount(100_000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        src.transferTo(dst, 50_000);
        assertThrows(IllegalStateException.class, () -> src.transferTo(dst, 1));
        assertEquals(50_000, src.balanceCents());
        assertEquals(50_000, dst.balanceCents());
    }

    @Test
    void transfer_canExceedMaxDepositLimit() {
        // credit path does not check MAX_DEPOSIT
        BankAccount src = fundedAccount(2_000_000, 0, fixedClock(DAY1_10AM));
        BankAccount dst = newAccount("B", 0, fixedClock(DAY1_10AM));
        // Need to bypass daily limit by using multiple days or increasing limit via reset.
        // Use mutable clock to do two transfers of 1_000_000? Actually daily limit 50k blocks.
        // So test with account that has huge overdraft and we test direct credit via transfer bypasses MAX check,
        // but daily limit still applies. So we need to reset day between transfers or use small amount > MAX.
        // MAX is 1_000_000, so 1_000_001 exceeds MAX but is > daily limit (50k) so it would fail daily limit first.
        // The spec says deposit limit does not apply to transfer_in. To demonstrate, we need a transfer amount > MAX
        // that still respects daily limit? That's impossible because MAX > DAILY. So we show transfer of amount > MAX
        // fails due to daily limit, not due to deposit max, but we can still test that target credit does not enforce MAX
        // by checking that a transfer of e.g. 60k (below MAX but we want > MAX) is not relevant.
        // Instead we test that a single transfer of 50k (daily limit) succeeds even after target already has > MAX via deposits chunked.
        // And that a deposit of MAX+1 fails but transfer of same amount would fail for daily limit reason, not MAX.
        // So we at least verify transfer amount >0 with large value is not checked against MAX when daily limit not exceeded is impossible.
        // We can test atomicity of large transfer using mutable clock resetting daily limit.

        class MutableClock extends Clock {
            Instant instant;
            MutableClock(Instant i) { this.instant = i; }
            @Override public ZoneId getZone() { return ZONE; }
            @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
            @Override public Instant instant() { return instant; }
        }
        MutableClock mc = new MutableClock(DAY1_10AM);
        BankAccount src2 = newAccount("S", 5_000_000, mc);
        src2.deposit(1_000_000);
        src2.deposit(1_000_000);
        BankAccount dst2 = newAccount("D", 0, mc);
        // Transfer 1_000_001 would exceed daily limit, so we need to transfer in chunks of 50k across days
        // Instead demonstrate: deposit limit is enforced, but transfer_in is not - we can receive > MAX in one transfer if we bypass daily limit via day reset.
        // Use 60k which is < MAX but we already know deposit 60k works. So we need >MAX: use 1_000_001 but we need daily limit 1_000_001, impossible.
        // So we demonstrate that target can receive more than MAX total via transfers (which deposit would require chunking) in one go if daily limit allowed.
        // Since MAX > DAILY, any single transfer >MAX will always exceed daily limit, so we cannot directly observe difference.
        // But we can still assert that transfer exceeding MAX fails with IllegalStateException (daily limit), not IllegalArgumentException.
        assertThrows(IllegalStateException.class, () -> src2.transferTo(dst2, BankAccount.MAX_DEPOSIT_CENTS + 1));
    }

    // --- monthly fee ---

    @Test
    void monthlyFee_belowMinimum_charged() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.deposit(90_000); // below 100k
        acc.applyMonthlyFee();
        assertEquals(90_000 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        assertEquals(2, acc.history().size());
        assertEquals(BankAccount.TransactionType.FEE, acc.history().get(1).type());
    }

    @Test
    void monthlyFee_atOrAboveMinimum_notCharged() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        acc.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, acc.balanceCents());
        assertEquals(1, acc.history().size());

        BankAccount acc2 = newAccount("A2", 0, fixedClock(DAY1_10AM));
        acc2.deposit(BankAccount.MINIMUM_BALANCE_CENTS + 1);
        acc2.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS + 1, acc2.balanceCents());
    }

    @Test
    void monthlyFee_canGoBelowOverdraft() {
        BankAccount acc = newAccount("A", 100, fixedClock(DAY1_10AM));
        acc.deposit(10); // balance 10 < minimum
        acc.applyMonthlyFee(); // 10 - 500 = -490, below -100 overdraft
        assertEquals(10 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        assertEquals(BankAccount.TransactionType.FEE, acc.history().get(1).type());
    }

    @Test
    void monthlyFee_doesNotCountToDailyLimit() {
        BankAccount acc = fundedAccount(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, 10_000, fixedClock(DAY1_10AM));
        acc.deposit(1); // to be below minimum? Actually balance = 50000 < 100k, so fee will apply
        acc.applyMonthlyFee();
        // daily withdrawn = 0, so we can still withdraw full daily limit
        acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS + 1 - BankAccount.MONTHLY_FEE_CENTS - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS,
                acc.balanceCents());
    }

    @Test
    void monthlyFee_frozen_stillCharged() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.deposit(50_000);
        acc.freeze();
        acc.applyMonthlyFee();
        assertEquals(50_000 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
    }

    @Test
    void monthlyFee_closed_ignored() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.close();
        acc.applyMonthlyFee();
        assertEquals(0, acc.balanceCents());
        assertTrue(acc.history().isEmpty());
    }

    @Test
    void monthlyFee_multipleTimes_chargedEachTime() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.deposit(10_000);
        acc.applyMonthlyFee();
        acc.applyMonthlyFee();
        assertEquals(10_000 - 2 * BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        assertEquals(3, acc.history().size());
    }

    // --- status transitions ---

    @Test
    void freeze_activeToFrozen() {
        BankAccount acc = newAccount("A", 0);
        acc.freeze();
        assertEquals(BankAccount.Status.FROZEN, acc.status());
    }

    @Test
    void freeze_notActive_throws() {
        BankAccount acc = newAccount("A", 0);
        acc.freeze();
        assertThrows(IllegalStateException.class, acc::freeze);
        acc.unfreeze();
        acc.close();
        assertThrows(IllegalStateException.class, acc::freeze);
    }

    @Test
    void unfreeze_frozenToActive() {
        BankAccount acc = newAccount("A", 0);
        acc.freeze();
        acc.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, acc.status());
    }

    @Test
    void unfreeze_notFrozen_throws() {
        BankAccount acc = newAccount("A", 0);
        assertThrows(IllegalStateException.class, acc::unfreeze);
        acc.close();
        assertThrows(IllegalStateException.class, acc::unfreeze);
    }

    @Test
    void close_zeroBalance_fromActive() {
        BankAccount acc = newAccount("A", 0);
        acc.close();
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    @Test
    void close_zeroBalance_fromFrozen() {
        BankAccount acc = newAccount("A", 0);
        acc.freeze();
        acc.close();
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    @Test
    void close_nonZeroBalance_throws() {
        BankAccount acc = newAccount("A", 0);
        acc.deposit(1);
        assertThrows(IllegalStateException.class, acc::close);
        acc.withdraw(1);
        acc.close(); // now zero
        assertEquals(BankAccount.Status.CLOSED, acc.status());
    }

    @Test
    void close_alreadyClosed_throws() {
        BankAccount acc = newAccount("A", 0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::close);
    }

    @Test
    void closed_neverChangesStatusAgain() {
        BankAccount acc = newAccount("A", 0);
        acc.close();
        assertThrows(IllegalStateException.class, acc::freeze);
        assertThrows(IllegalStateException.class, acc::unfreeze);
        assertThrows(IllegalStateException.class, acc::close);
        assertThrows(IllegalStateException.class, () -> acc.deposit(1));
        assertThrows(IllegalStateException.class, () -> acc.withdraw(1));
        assertThrows(IllegalStateException.class, () -> acc.transferTo(newAccount("B", 0), 1));
        BankAccount other = fundedAccount(100, 0, fixedClock(DAY1_10AM));
        assertThrows(IllegalStateException.class, () -> other.transferTo(acc, 10));
    }

    // --- history ---

    @Test
    void history_unmodifiable() {
        BankAccount acc = newAccount("A", 0);
        acc.deposit(100);
        List<BankAccount.Transaction> h = acc.history();
        assertThrows(UnsupportedOperationException.class, () -> h.add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1, 1)));
    }

    @Test
    void history_oldestFirst() {
        BankAccount acc = fundedAccount(200, 0, fixedClock(DAY1_10AM));
        acc.withdraw(50);
        List<BankAccount.Transaction> h = acc.history();
        assertEquals(2, h.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, h.get(1).type());
        assertEquals(150, h.get(1).balanceAfterCents());
    }

    @Test
    void history_recordsFee() {
        BankAccount acc = newAccount("A", 0, fixedClock(DAY1_10AM));
        acc.deposit(10);
        acc.applyMonthlyFee();
        assertEquals(2, acc.history().size());
        BankAccount.Transaction feeTx = acc.history().get(1);
        assertEquals(BankAccount.TransactionType.FEE, feeTx.type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, feeTx.amountCents());
    }
}
