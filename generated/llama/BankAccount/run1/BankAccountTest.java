package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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

    private Clock fixedClockDay1;
    private BankAccount account;
    private BankAccount target;

    @BeforeEach
    void setUp() {
        fixedClockDay1 = Clock.fixed(DAY1_10AM, ZONE);
        account = new BankAccount("A-1", 20_000, fixedClockDay1);
        target = new BankAccount("B-1", 0, fixedClockDay1);
    }

    // helpers
    private static BankAccount accountWithBalance(long balanceCents, Clock clock, long overdraft) {
        BankAccount acc = new BankAccount("test", overdraft, clock);
        if (balanceCents > 0) {
            long remaining = balanceCents;
            while (remaining > 0) {
                long chunk = Math.min(remaining, BankAccount.MAX_DEPOSIT_CENTS);
                acc.deposit(chunk);
                remaining -= chunk;
            }
        } else if (balanceCents < 0) {
            acc.withdraw(-balanceCents);
        }
        return acc;
    }

    // ---- constructor ----

    @Test
    void constructor_valid() {
        BankAccount a = new BankAccount("id", 0);
        assertEquals("id", a.id());
        assertEquals(0, a.balanceCents());
        assertEquals(BankAccount.Status.ACTIVE, a.status());
    }

    @Test
    void constructor_nullId_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(null, 0, fixedClockDay1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "\t\n"})
    void constructor_blankId_throwsIllegalArgument(String id) {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(id, 0, fixedClockDay1));
    }

    @Test
    void constructor_negativeOverdraft_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("x", -1, fixedClockDay1));
    }

    @Test
    void constructor_nullClock_throwsNullPointer() {
        assertThrows(NullPointerException.class, () -> new BankAccount("x", 0, null));
    }

    // ---- deposit ----

    @Test
    void deposit_normal_increasesBalanceAndHistory() {
        account.deposit(5000);
        assertEquals(5000, account.balanceCents());
        List<BankAccount.Transaction> h = account.history();
        assertEquals(1, h.size());
        assertEquals(BankAccount.TransactionType.DEPOSIT, h.get(0).type());
        assertEquals(5000, h.get(0).amountCents());
        assertEquals(5000, h.get(0).balanceAfterCents());
    }

    @Test
    void deposit_maxAllowed_succeeds() {
        account.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertEquals(BankAccount.MAX_DEPOSIT_CENTS, account.balanceCents());
    }

    @Test
    void deposit_overMax_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        assertEquals(0, account.balanceCents());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -100})
    void deposit_zeroOrNegative_throwsIllegalArgument(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.deposit(amount));
    }

    @Test
    void deposit_whenFrozen_allowed() {
        account.freeze();
        account.deposit(100);
        assertEquals(100, account.balanceCents());
    }

    @Test
    void deposit_whenClosed_throwsIllegalState() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.deposit(100));
    }

    // ---- withdraw ----

    @Test
    void withdraw_normal() {
        account.deposit(10_000);
        account.withdraw(3_000);
        assertEquals(7_000, account.balanceCents());
        assertEquals(2, account.history().size());
        assertEquals(BankAccount.TransactionType.WITHDRAWAL, account.history().get(1).type());
    }

    @Test
    void withdraw_exactlyToOverdraftLimit_allowed() {
        BankAccount acc = new BankAccount("ov", 5000, fixedClockDay1);
        acc.withdraw(5000);
        assertEquals(-5000, acc.balanceCents());
    }

    @Test
    void withdraw_belowOverdraft_throwsInsufficientFundsWithShortfall() {
        BankAccount acc = new BankAccount("ov", 1000, fixedClockDay1);
        BankAccount.InsufficientFundsException ex = assertThrows(
                BankAccount.InsufficientFundsException.class, () -> acc.withdraw(1001));
        assertEquals(1, ex.shortfallCents());
        assertEquals(0, acc.balanceCents());
        assertTrue(acc.history().isEmpty());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5})
    void withdraw_invalidAmount_throwsIllegalArgument(long amount) {
        assertThrows(IllegalArgumentException.class, () -> account.withdraw(amount));
    }

    @Test
    void withdraw_whenFrozen_throwsIllegalState() {
        account.deposit(1000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
        assertEquals(1000, account.balanceCents());
    }

    @Test
    void withdraw_whenClosed_throwsIllegalState() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.withdraw(100));
    }

    // ---- daily limit ----

    @Test
    void dailyLimit_exactLimit_allowed() {
        account.deposit(100_000);
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_exceed_throwsIllegalStateAndNoBalanceChange() {
        account.deposit(100_000);
        account.withdraw(30_000);
        assertThrows(IllegalStateException.class, () -> account.withdraw(20_001));
        assertEquals(70_000, account.balanceCents());
        assertEquals(20_000, account.remainingDailyLimitCents());
    }

    @Test
    void dailyLimit_multipleWithdraws_sumEnforced() {
        account.deposit(100_000);
        account.withdraw(20_000);
        account.withdraw(20_000);
        assertThrows(IllegalStateException.class, () -> account.withdraw(10_001));
        account.withdraw(10_000); // exactly reaches limit
        assertEquals(50_000, account.balanceCents());
    }

    @Test
    void dailyLimit_resetsWhenDateChanges() {
        Clock clockDay1 = Clock.fixed(DAY1_10AM, ZONE);
        Clock clockDay2 = Clock.fixed(DAY2_10AM, ZONE);
        // use same underlying account but clock is fixed; need to simulate day change via mutable clock?
        // We create two accounts sharing logic: test with account that uses day1, then we check withdrawnToday resets
        // by constructing an account with clock that we can change by creating new BankAccount with same history? Instead test behavior:
        // deposit and withdraw on day1 up to limit, then new account with clock day2 should have full limit.
        // To test reset on same instance, we use a Clock that returns different dates on subsequent calls:
        // Instead we test via transferring clock instance that changes date: use fixed clocks and verify logic via remainingDailyLimit after day change
        BankAccount acc = new BankAccount("reset", 0, clockDay1);
        acc.deposit(100_000);
        acc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, acc.remainingDailyLimitCents());

        // Simulate next day by creating account with day2 clock but same balance? For same object we need a custom clock.
        // We will use a clock that we can advance: create account with day1, withdraw, then replace clock field via reflection is not allowed.
        // So we test reset by using an account whose clock is day1, then we call remainingDailyLimit after advancing clock via a new BankAccount that uses a clock wrapper.
        // Simpler: use a mutable clock implementation for this test via anonymous subclass? Instead test reset directly by constructing account with day1 and performing withdrawal,
        // then verifying that an account with day2 clock has fresh limit (indirectly proving withdrawnToday checks LocalDate.now).
        // To actually test same instance reset, we use Clock.fixed for day1 to fill, then we test that a new account on day2 starts fresh,
        // and we also test that our account instance after we move clock forward resets.

        // Create a mutable clock holder
        Clock[] holder = new Clock[]{Clock.fixed(DAY1_10AM, ZONE)};
        Clock mutable = new Clock() {
            @Override public ZoneId getZone() { return ZONE; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return holder[0].instant(); }
        };
        BankAccount mutableAcc = new BankAccount("mut", 0, mutable);
        mutableAcc.deposit(100_000);
        mutableAcc.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, mutableAcc.remainingDailyLimitCents());
        holder[0] = Clock.fixed(DAY2_10AM, ZONE);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, mutableAcc.remainingDailyLimitCents());
        mutableAcc.withdraw(1000);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS - 1000, mutableAcc.remainingDailyLimitCents());
    }

    @Test
    void remainingDailyLimit_initial_full() {
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.remainingDailyLimitCents());
    }

    // ---- transferTo ----

    @Test
    void transfer_normal_atomicAndHistory() {
        account.deposit(10_000);
        account.transferTo(target, 4_000);
        assertEquals(6_000, account.balanceCents());
        assertEquals(4_000, target.balanceCents());

        assertEquals(BankAccount.TransactionType.TRANSFER_OUT, account.history().get(1).type());
        assertEquals(4_000, account.history().get(1).amountCents());
        assertEquals(6_000, account.history().get(1).balanceAfterCents());

        assertEquals(BankAccount.TransactionType.TRANSFER_IN, target.history().get(0).type());
        assertEquals(4_000, target.history().get(0).amountCents());
        assertEquals(4_000, target.history().get(0).balanceAfterCents());
    }

    @Test
    void transfer_toSelf_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(account, 100));
    }

    @Test
    void transfer_nullTarget_throwsNullPointer() {
        assertThrows(NullPointerException.class, () -> account.transferTo(null, 100));
    }

    @Test
    void transfer_invalidAmount_throwsIllegalArgument() {
        assertThrows(IllegalArgumentException.class, () -> account.transferTo(target, 0));
    }

    @Test
    void transfer_insufficientFunds_atomicNoChange() {
        account.deposit(1_000);
        assertThrows(BankAccount.InsufficientFundsException.class, () -> account.transferTo(target, 5_000));
        assertEquals(1_000, account.balanceCents());
        assertEquals(0, target.balanceCents());
        assertEquals(1, account.history().size());
        assertTrue(target.history().isEmpty());
    }

    @Test
    void transfer_dailyLimitExceeded_atomicNoChange() {
        account.deposit(100_000);
        account.withdraw(40_000);
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 11_000));
        assertEquals(60_000, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transfer_sourceFrozen_throwsIllegalState() {
        account.deposit(5_000);
        account.freeze();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1_000));
        assertEquals(5_000, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transfer_targetClosed_throwsIllegalStateAndSourceUnchanged() {
        account.deposit(5_000);
        target.close();
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1_000));
        assertEquals(5_000, account.balanceCents());
        assertEquals(0, target.balanceCents());
    }

    @Test
    void transfer_targetFrozen_allowed() {
        account.deposit(5_000);
        target.freeze();
        account.transferTo(target, 1_000);
        assertEquals(4_000, account.balanceCents());
        assertEquals(1_000, target.balanceCents());
    }

    @Test
    void transfer_countsTowardsDailyLimit() {
        account.deposit(100_000);
        account.transferTo(target, 30_000);
        assertEquals(20_000, account.remainingDailyLimitCents());
        account.withdraw(20_000);
        assertEquals(0, account.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> account.transferTo(target, 1));
    }

    // ---- monthly fee ----

    @Test
    void monthlyFee_belowMinimum_charges() {
        account.deposit(50_000); // below 100_000 minimum
        account.applyMonthlyFee();
        assertEquals(50_000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
        assertEquals(BankAccount.TransactionType.FEE, account.history().get(1).type());
        assertEquals(BankAccount.MONTHLY_FEE_CENTS, account.history().get(1).amountCents());
    }

    @Test
    void monthlyFee_atOrAboveMinimum_noCharge() {
        account.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        account.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, account.balanceCents());
        assertEquals(1, account.history().size());
    }

    @Test
    void monthlyFee_belowMinimum_evenIfOverdraftAllowed() {
        BankAccount acc = new BankAccount("fee", 1000, fixedClockDay1);
        acc.deposit(100); // far below minimum, balance 100
        acc.withdraw(500); // balance -400, overdraft allows
        // now balance -400 < minimum, fee should be charged even though it goes below overdraft limit
        acc.applyMonthlyFee();
        assertEquals(-400 - BankAccount.MONTHLY_FEE_CENTS, acc.balanceCents());
        assertEquals(-1400, acc.balanceCents()); // -400 -500
        // According spec fee may take below overdraft limit: test that it does not throw
        assertEquals(3, acc.history().size());
        assertEquals(BankAccount.TransactionType.FEE, acc.history().get(2).type());
    }

    @Test
    void monthlyFee_doesNotCountTowardsDailyLimit() {
        account.deposit(10_000);
        account.applyMonthlyFee(); // balance 9500
        account.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS); // should still allow full daily limit
        assertEquals(10_000 - BankAccount.MONTHLY_FEE_CENTS - BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, account.balanceCents());
    }

    @Test
    void monthlyFee_whenClosed_ignored() {
        account.close();
        account.applyMonthlyFee();
        assertEquals(0, account.balanceCents());
        assertTrue(account.history().isEmpty());
    }

    @Test
    void monthlyFee_whenFrozen_chargedIfBelowMinimum() {
        account.deposit(10_000);
        account.freeze();
        account.applyMonthlyFee();
        assertEquals(10_000 - BankAccount.MONTHLY_FEE_CENTS, account.balanceCents());
    }

    // ---- status transitions ----

    @Test
    void freeze_onlyActive() {
        account.freeze();
        assertEquals(BankAccount.Status.FROZEN, account.status());
        assertThrows(IllegalStateException.class, () -> account.freeze());
    }

    @Test
    void unfreeze_onlyFrozen() {
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        account.freeze();
        account.unfreeze();
        assertEquals(BankAccount.Status.ACTIVE, account.status());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
    }

    @Test
    void close_requiresZeroBalance() {
        account.deposit(100);
        assertThrows(IllegalStateException.class, () -> account.close());
        account.withdraw(100);
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void close_fromFrozen_allowed() {
        account.freeze();
        account.close();
        assertEquals(BankAccount.Status.CLOSED, account.status());
    }

    @Test
    void close_alreadyClosed_throws() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    @Test
    void closed_neverChangesStatusAgain() {
        account.close();
        assertThrows(IllegalStateException.class, () -> account.freeze());
        assertThrows(IllegalStateException.class, () -> account.unfreeze());
        assertThrows(IllegalStateException.class, () -> account.close());
    }

    // ---- history ----

    @Test
    void history_unmodifiableAndOrdered() {
        account.deposit(1000);
        account.withdraw(200);
        List<BankAccount.Transaction> h = account.history();
        assertEquals(2, h.size());
        assertEquals(1000, h.get(0).balanceAfterCents());
        assertEquals(800, h.get(1).balanceAfterCents());
        assertThrows(UnsupportedOperationException.class, () -> h.add(new BankAccount.Transaction(BankAccount.TransactionType.DEPOSIT, 1, 1)));
    }

    @Test
    void overdraftLimitGetter() {
        assertEquals(20_000, account.overdraftLimitCents());
    }

    @Test
    void idGetter() {
        assertEquals("A-1", account.id());
    }
}
