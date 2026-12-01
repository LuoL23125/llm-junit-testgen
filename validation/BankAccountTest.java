package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

// Validation suite (not an experimental baseline).
class BankAccountTest {

    private static final class MutableClock extends Clock {
        Instant instant = Instant.parse("2026-10-10T12:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return instant; }
    }

    private final MutableClock clock = new MutableClock();

    private BankAccount account(long overdraft) {
        return new BankAccount("acc-1", overdraft, clock);
    }

    @Test
    void overdraftBoundaryIsInclusive() {
        BankAccount a = account(10_000);
        a.deposit(5_000);
        a.withdraw(15_000);
        assertEquals(-10_000, a.balanceCents());
        BankAccount.InsufficientFundsException ex =
                assertThrows(BankAccount.InsufficientFundsException.class, () -> a.withdraw(1));
        assertEquals(1, ex.shortfallCents());
    }

    @Test
    void dailyLimitResetsOnNewDay() {
        BankAccount a = account(0);
        a.deposit(200_000);
        a.withdraw(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS);
        assertEquals(0, a.remainingDailyLimitCents());
        assertThrows(IllegalStateException.class, () -> a.withdraw(1));
        clock.instant = clock.instant.plusSeconds(86_400);
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
        a.withdraw(100);
    }

    @Test
    void transferIsAtomic() {
        BankAccount a = account(0);
        BankAccount b = new BankAccount("acc-2", 0, clock);
        a.deposit(1_000);
        b.close();
        assertThrows(IllegalStateException.class, () -> a.transferTo(b, 500));
        assertEquals(1_000, a.balanceCents());
        assertEquals(1, a.history().size());
        assertEquals(BankAccount.DAILY_WITHDRAWAL_LIMIT_CENTS, a.remainingDailyLimitCents());
    }

    @Test
    void transferRecordsBothSides() {
        BankAccount a = account(0);
        BankAccount b = new BankAccount("acc-2", 0, clock);
        a.deposit(1_000);
        b.freeze();
        a.transferTo(b, 400);
        assertEquals(600, a.balanceCents());
        assertEquals(400, b.balanceCents());
        assertEquals(new BankAccount.Transaction(BankAccount.TransactionType.TRANSFER_OUT, 400, 600),
                a.history().get(1));
        assertEquals(List.of(new BankAccount.Transaction(BankAccount.TransactionType.TRANSFER_IN, 400, 400)),
                b.history());
        assertThrows(IllegalStateException.class, () -> b.transferTo(a, 1));
        assertThrows(IllegalArgumentException.class, () -> a.transferTo(a, 1));
    }

    @Test
    void statusTransitions() {
        BankAccount a = account(0);
        a.freeze();
        a.deposit(100);
        assertThrows(IllegalStateException.class, () -> a.withdraw(10));
        assertThrows(IllegalStateException.class, a::freeze);
        a.unfreeze();
        assertThrows(IllegalStateException.class, a::unfreeze);
        assertThrows(IllegalStateException.class, a::close);
        a.withdraw(100);
        a.close();
        assertEquals(BankAccount.Status.CLOSED, a.status());
        assertThrows(IllegalStateException.class, () -> a.deposit(1));
        assertThrows(IllegalStateException.class, a::close);
        assertThrows(IllegalStateException.class, a::freeze);
        a.applyMonthlyFee();
        assertEquals(0, a.balanceCents());
    }

    @Test
    void monthlyFee() {
        BankAccount a = account(0);
        a.deposit(BankAccount.MINIMUM_BALANCE_CENTS);
        a.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS, a.balanceCents());
        a.withdraw(1);
        a.applyMonthlyFee();
        assertEquals(BankAccount.MINIMUM_BALANCE_CENTS - 501, a.balanceCents());
        BankAccount empty = account(0);
        empty.applyMonthlyFee();
        assertEquals(-500, empty.balanceCents());
    }

    @Test
    void validation() {
        BankAccount a = account(0);
        assertThrows(IllegalArgumentException.class, () -> a.deposit(0));
        assertThrows(IllegalArgumentException.class, () -> a.withdraw(-1));
        assertThrows(IllegalArgumentException.class, () -> a.deposit(BankAccount.MAX_DEPOSIT_CENTS + 1));
        a.deposit(BankAccount.MAX_DEPOSIT_CENTS);
        assertThrows(IllegalArgumentException.class, () -> new BankAccount(" ", 0, clock));
        assertThrows(IllegalArgumentException.class, () -> new BankAccount("x", -1, clock));
        assertThrows(NullPointerException.class, () -> new BankAccount("x", 0, null));
        assertThrows(NullPointerException.class, () -> a.transferTo(null, 1));
        assertThrows(UnsupportedOperationException.class, () -> a.history().clear());
        assertEquals("acc-1", a.id());
        assertEquals(0, a.overdraftLimitCents());
    }
}
