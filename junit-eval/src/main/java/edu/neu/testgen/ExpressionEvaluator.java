package edu.neu.testgen;

import java.util.Map;
import java.util.Objects;

/**
 * Evaluates integer arithmetic expressions such as {@code "2 * (x + 3) ^ 2"}.
 *
 * <h2>Grammar (highest precedence last)</h2>
 * <pre>
 *   expression := term   (('+' | '-') term)*
 *   term       := unary  (('*' | '/' | '%') unary)*
 *   unary      := ('-' | '+') unary | power
 *   power      := primary ('^' unary)?
 *   primary    := NUMBER | IDENTIFIER | '(' expression ')'
 * </pre>
 *
 * <h2>Rules</h2>
 * <ul>
 *   <li>All values are {@code long}. {@code +}, {@code -}, {@code *} and {@code ^} throw
 *       {@link ArithmeticException} on overflow instead of wrapping around.</li>
 *   <li>{@code /} truncates toward zero and {@code %} takes the sign of the dividend
 *       (Java semantics): {@code -7 / 2 == -3}, {@code -7 % 3 == -1}.
 *       Dividing by zero (with either operator) throws {@link ArithmeticException}.</li>
 *   <li>{@code ^} is exponentiation and is <b>right-associative</b>:
 *       {@code 2 ^ 3 ^ 2 == 2 ^ 9 == 512}. The exponent must be {@code >= 0}, otherwise
 *       {@link ArithmeticException}. {@code 0 ^ 0 == 1}.</li>
 *   <li>Unary minus binds <b>looser</b> than {@code ^}: {@code -2 ^ 2 == -(2 ^ 2) == -4},
 *       but {@code (-2) ^ 2 == 4}. A unary operator may follow {@code ^}: {@code 2 ^ -1}
 *       parses, then fails because the exponent is negative.</li>
 *   <li>Whitespace (spaces and tabs) between tokens is ignored.</li>
 *   <li>A NUMBER is one or more decimal digits; a literal that does not fit in a {@code long}
 *       is a syntax error.</li>
 *   <li>An IDENTIFIER matches {@code [A-Za-z_][A-Za-z0-9_]*} and is looked up in the variable
 *       map; identifiers are case-sensitive.</li>
 *   <li>Parentheses may be nested at most {@value #MAX_DEPTH} levels deep;
 *       {@code "((1))"} has depth 2.</li>
 * </ul>
 *
 * <p>Any syntax problem (null, blank, unexpected or missing token, unknown variable,
 * nesting too deep, literal too large) throws {@link IllegalArgumentException}.
 */
public final class ExpressionEvaluator {

    /** Maximum nesting depth of parentheses. */
    public static final int MAX_DEPTH = 32;

    private final Map<String, Long> variables;
    private String input;
    private int pos;
    private int depth;

    /** Creates an evaluator with no variables. */
    public ExpressionEvaluator() {
        this(Map.of());
    }

    /**
     * Creates an evaluator that resolves identifiers from {@code variables}.
     *
     * @throws NullPointerException if the map, or any key or value in it, is null
     */
    public ExpressionEvaluator(Map<String, Long> variables) {
        Objects.requireNonNull(variables, "variables");
        variables.forEach((k, v) -> {
            Objects.requireNonNull(k, "variable name");
            Objects.requireNonNull(v, "value of " + k);
        });
        this.variables = Map.copyOf(variables);
    }

    /**
     * Evaluates {@code expression}.
     *
     * @throws IllegalArgumentException on any syntax error (see class docs)
     * @throws ArithmeticException      on overflow, division by zero, or a negative exponent
     */
    public long evaluate(String expression) {
        if (expression == null || expression.isBlank()) {
            throw new IllegalArgumentException("expression is empty");
        }
        input = expression;
        pos = 0;
        depth = 0;
        long value = parseExpression();
        skipWhitespace();
        if (pos < input.length()) {
            throw error("unexpected '" + input.charAt(pos) + "'");
        }
        return value;
    }

    private long parseExpression() {
        long value = parseTerm();
        while (true) {
            if (accept('+')) {
                value = Math.addExact(value, parseTerm());
            } else if (accept('-')) {
                value = Math.subtractExact(value, parseTerm());
            } else {
                return value;
            }
        }
    }

    private long parseTerm() {
        long value = parseUnary();
        while (true) {
            if (accept('*')) {
                value = Math.multiplyExact(value, parseUnary());
            } else if (accept('/')) {
                long divisor = parseUnary();
                if (divisor == 0) {
                    throw new ArithmeticException("division by zero");
                }
                if (value == Long.MIN_VALUE && divisor == -1) {
                    throw new ArithmeticException("long overflow");
                }
                value = value / divisor;
            } else if (accept('%')) {
                long divisor = parseUnary();
                if (divisor == 0) {
                    throw new ArithmeticException("division by zero");
                }
                value = value % divisor;
            } else {
                return value;
            }
        }
    }

    private long parseUnary() {
        if (accept('-')) {
            return Math.negateExact(parseUnary());
        }
        if (accept('+')) {
            return parseUnary();
        }
        return parsePower();
    }

    private long parsePower() {
        long base = parsePrimary();
        if (accept('^')) {
            long exponent = parseUnary();
            return power(base, exponent);
        }
        return base;
    }

    private long parsePrimary() {
        skipWhitespace();
        if (pos >= input.length()) {
            throw error("unexpected end of expression");
        }
        char c = input.charAt(pos);
        if (c == '(') {
            pos++;
            depth++;
            if (depth > MAX_DEPTH) {
                throw error("parentheses nested deeper than " + MAX_DEPTH);
            }
            long value = parseExpression();
            if (!accept(')')) {
                throw error("missing ')'");
            }
            depth--;
            return value;
        }
        if (isDigit(c)) {
            int start = pos;
            while (pos < input.length() && isDigit(input.charAt(pos))) {
                pos++;
            }
            String literal = input.substring(start, pos);
            try {
                return Long.parseLong(literal);
            } catch (NumberFormatException e) {
                throw error("number too large: " + literal);
            }
        }
        if (isIdentifierStart(c)) {
            int start = pos;
            while (pos < input.length()
                    && (isIdentifierStart(input.charAt(pos)) || isDigit(input.charAt(pos)))) {
                pos++;
            }
            String name = input.substring(start, pos);
            Long value = variables.get(name);
            if (value == null) {
                throw error("unknown variable '" + name + "'");
            }
            return value;
        }
        throw error("unexpected '" + c + "'");
    }

    private static long power(long base, long exponent) {
        if (exponent < 0) {
            throw new ArithmeticException("negative exponent: " + exponent);
        }
        // Bases 0, 1 and -1 never overflow, so handle them without looping
        // 底数为 0、1、-1 时永远不会溢出，直接算，避免指数很大时空转
        if (base == 0) {
            return exponent == 0 ? 1 : 0;
        }
        if (base == 1) {
            return 1;
        }
        if (base == -1) {
            return exponent % 2 == 0 ? 1 : -1;
        }
        long result = 1;
        for (long i = 0; i < exponent; i++) {
            result = Math.multiplyExact(result, base); // |base| >= 2 overflows within 63 steps
        }
        return result;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isIdentifierStart(char c) {
        return c >= 'A' && c <= 'Z' || c >= 'a' && c <= 'z' || c == '_';
    }

    private boolean accept(char expected) {
        skipWhitespace();
        if (pos < input.length() && input.charAt(pos) == expected) {
            pos++;
            return true;
        }
        return false;
    }

    private void skipWhitespace() {
        while (pos < input.length() && (input.charAt(pos) == ' ' || input.charAt(pos) == '\t')) {
            pos++;
        }
    }

    private IllegalArgumentException error(String message) {
        return new IllegalArgumentException(message + " at position " + pos);
    }
}
