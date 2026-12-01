package edu.neu.testgen;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * A bank account that stores money as {@code long} cents.
 *
 * <h2>Status rules</h2>
 * <table>
 *   <tr><th>Operation</th><th>ACTIVE</th><th>FROZEN</th><th>CLOSED</th></tr>
 *   <tr><td>deposit</td><td>yes</td><td>yes</td><td>no</td></tr>
 *   <tr><td>withdraw / send transfer</td><td>yes</td><td>no</td><td>no</td></tr>
 *   <tr><td>receive transfer</td><td>yes</td><td>yes</td><td>no</td></tr>
 *   <tr><td>monthly fee</td><td>yes</td><td>yes</td><td>no (ignored)</td></tr>
 * </table>
 * A disallowed operation throws {@link IllegalStateException}.
 * {@link #freeze()} only works on ACTIVE accounts and {@link #unfreeze()} only on FROZEN
 * ones; {@link #close()} needs a balance of exactly zero and works from ACTIVE or FROZEN.
 * A CLOSED account can never change status again.
 *
 * <h2>Money rules</h2>
 * <ul>
 *   <li>Amounts must be {@code > 0}, otherwise {@link IllegalArgumentException}.</li>
 *   <li>A single deposit may not exceed {@link #MAX_DEPOSIT_CENTS}.</li>
 *   <li>A withdrawal may take the balance down to exactly {@code -overdraftLimitCents},
 *       but not below; going below throws {@link InsufficientFundsException}.</li>
 *   <li>Withdrawals (including sent transfers) are limited to {@link #DAILY_WITHDRAWAL_LIMIT_CENTS}
 *       in total per calendar day, as given by the account's {@link Clock}. Going over the
 *       limit throws {@link IllegalStateException}. The total resets when the date changes.</li>
 *   <li>{@link #transferTo} is atomic: if any rule fails, neither account changes.</li>
 *   <li>{@link #applyMonthlyFee()} charges {@link #MONTHLY_FEE_CENTS} when the balance is
 *       below {@link #MINIMUM_BALANCE_CENTS}. The fee is charged even if it takes the balance
 *       below the overdraft limit, and it does not count towards the daily limit.</li>
 * </ul>
 *
 * <p>Every successful balance change is recorded in {@link #history()}.
 */
public final class BankAccount {

    public static final long MAX_DEPOSIT_CENTS = 1_000_000;          // $10,000.00
    public static final long DAILY_WITHDRAWAL_LIMIT_CENTS = 50_000;  // $500.00
    public static final long MINIMUM_BALANCE_CENTS = 100_000;        // $1,000.00
    public static final long MONTHLY_FEE_CENTS = 500;                // $5.00

    public enum Status { ACTIVE, FROZEN, CLOSED }

    public enum TransactionType { DEPOSIT, WITHDRAWAL, TRANSFER_IN, TRANSFER_OUT, FEE }

    /** One balance change. {@code amountCents} is always positive. */
    public record Transaction(TransactionType type, long amountCents, long balanceAfterCents) { }

    /** Thrown when a withdrawal would go below the overdraft limit. */
    public static final class InsufficientFundsException extends RuntimeException {
        private final long shortfallCents;

        public InsufficientFundsException(long shortfallCents) {
            super("insufficient funds, short by " + shortfallCents + " cents");
            this.shortfallCents = shortfallCents;
        }

        /** How many more cents would have been needed. */
        public long shortfallCents() {
            return shortfallCents;
        }
    }

    private final String id;
    private final long overdraftLimitCents;
    private final Clock clock;
    private final List<Transaction> history = new ArrayList<>();
    private long balanceCents;
    private Status status = Status.ACTIVE;
    private LocalDate withdrawalDay;
    private long withdrawnTodayCents;

    /** Creates an account that uses the system clock. */
    public BankAccount(String id, long overdraftLimitCents) {
        this(id, overdraftLimitCents, Clock.systemDefaultZone());
    }

    /**
     * @throws IllegalArgumentException if {@code id} is null or blank, or the limit is negative
     * @throws NullPointerException     if {@code clock} is null
     */
    public BankAccount(String id, long overdraftLimitCents, Clock clock) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("id must not be blank");
        }
        if (overdraftLimitCents < 0) {
            throw new IllegalArgumentException("overdraft limit must be >= 0");
        }
        this.id = id;
        this.overdraftLimitCents = overdraftLimitCents;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void deposit(long cents) {
        checkAmount(cents);
        if (cents > MAX_DEPOSIT_CENTS) {
            throw new IllegalArgumentException("deposit exceeds " + MAX_DEPOSIT_CENTS + " cents");
        }
        requireCanReceive();
        credit(TransactionType.DEPOSIT, cents);
    }

    public void withdraw(long cents) {
        checkAmount(cents);
        checkCanSend(cents);
        debit(TransactionType.WITHDRAWAL, cents);
    }

    /**
     * Moves {@code cents} from this account to {@code target}.
     *
     * @throws IllegalArgumentException if {@code target} is this account or the amount is invalid
     * @throws NullPointerException     if {@code target} is null
     */
    public void transferTo(BankAccount target, long cents) {
        Objects.requireNonNull(target, "target");
        if (target == this) {
            throw new IllegalArgumentException("cannot transfer to the same account");
        }
        checkAmount(cents);
        checkCanSend(cents);
        target.requireCanReceive();
        debit(TransactionType.TRANSFER_OUT, cents);
        target.credit(TransactionType.TRANSFER_IN, cents);
    }

    /** Charges the monthly fee if the balance is below the minimum. Ignored when CLOSED. */
    public void applyMonthlyFee() {
        if (status == Status.CLOSED) {
            return;
        }
        if (balanceCents < MINIMUM_BALANCE_CENTS) {
            balanceCents -= MONTHLY_FEE_CENTS;
            history.add(new Transaction(TransactionType.FEE, MONTHLY_FEE_CENTS, balanceCents));
        }
    }

    public void freeze() {
        if (status != Status.ACTIVE) {
            throw new IllegalStateException("only an ACTIVE account can be frozen");
        }
        status = Status.FROZEN;
    }

    public void unfreeze() {
        if (status != Status.FROZEN) {
            throw new IllegalStateException("only a FROZEN account can be unfrozen");
        }
        status = Status.ACTIVE;
    }

    public void close() {
        if (status == Status.CLOSED) {
            throw new IllegalStateException("account is already closed");
        }
        if (balanceCents != 0) {
            throw new IllegalStateException("balance must be zero to close");
        }
        status = Status.CLOSED;
    }

    public String id() {
        return id;
    }

    public long balanceCents() {
        return balanceCents;
    }

    public Status status() {
        return status;
    }

    public long overdraftLimitCents() {
        return overdraftLimitCents;
    }

    /** Cents still allowed to be withdrawn today. */
    public long remainingDailyLimitCents() {
        return DAILY_WITHDRAWAL_LIMIT_CENTS - withdrawnToday();
    }

    /** Unmodifiable view of all balance changes, oldest first. */
    public List<Transaction> history() {
        return Collections.unmodifiableList(history);
    }

    private static void checkAmount(long cents) {
        if (cents <= 0) {
            throw new IllegalArgumentException("amount must be > 0: " + cents);
        }
    }

    private void requireCanReceive() {
        if (status == Status.CLOSED) {
            throw new IllegalStateException("account " + id + " is closed");
        }
    }

    private void checkCanSend(long cents) {
        if (status != Status.ACTIVE) {
            throw new IllegalStateException("account " + id + " is " + status);
        }
        if (withdrawnToday() + cents > DAILY_WITHDRAWAL_LIMIT_CENTS) {
            throw new IllegalStateException("daily withdrawal limit exceeded");
        }
        long newBalance = balanceCents - cents;
        if (newBalance < -overdraftLimitCents) {
            throw new InsufficientFundsException(-overdraftLimitCents - newBalance);
        }
    }

    private long withdrawnToday() {
        LocalDate today = LocalDate.now(clock);
        if (!today.equals(withdrawalDay)) {
            withdrawalDay = today;
            withdrawnTodayCents = 0;
        }
        return withdrawnTodayCents;
    }

    private void credit(TransactionType type, long cents) {
        balanceCents += cents;
        history.add(new Transaction(type, cents, balanceCents));
    }

    private void debit(TransactionType type, long cents) {
        withdrawnToday();
        withdrawnTodayCents += cents;
        balanceCents -= cents;
        history.add(new Transaction(type, cents, balanceCents));
    }
}
