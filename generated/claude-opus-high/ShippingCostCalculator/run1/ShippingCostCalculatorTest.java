package edu.neu.testgen;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new ShippingCostCalculator();
    }

    private BigDecimal quote(String weight, Zone zone, boolean express, String subtotal, String promo) {
        return calculator.quote(new BigDecimal(weight), zone, express, new BigDecimal(subtotal), promo);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(new BigDecimal(expected), actual, "value and scale must match");
        assertEquals(2, actual.scale(), "result must have scale 2");
    }

    @Nested
    @DisplayName("Normal behavior")
    class NormalBehavior {

        @ParameterizedTest(name = "{0} kg, {1}, express={2}, subtotal={3}, promo={4} -> {5}")
        @CsvSource(nullValues = "NONE", value = {
                // base cost per zone
                "1.0,  DOMESTIC,      false, 0.00, NONE,   6.45",
                "2.0,  CONTINENTAL,   false, 0.00, NONE,   14.56",
                "3.0,  INTERNATIONAL, false, 0.00, NONE,   30.42",
                "2.5,  INTERNATIONAL, false, 0.00, NONE,   27.95",
                // express
                "1.0,  DOMESTIC,      true,  0.00, NONE,   9.67",
                "2.0,  CONTINENTAL,   true,  0.00, NONE,   21.84",
                // SHIP10
                "1.0,  DOMESTIC,      false, 0.00, SHIP10, 5.80",
                "2.0,  CONTINENTAL,   false, 0.00, SHIP10, 13.10",
                "2.0,  CONTINENTAL,   true,  0.00, SHIP10, 19.66",
                "1.0,  DOMESTIC,      true,  200,  SHIP10, 8.70",
                // FLAT3
                "1.0,  DOMESTIC,      false, 0.00, FLAT3,  3.33",
                "2.0,  CONTINENTAL,   false, 0.00, FLAT3,  11.44",
                // FLAT3 applied after express: (14.00 * 1.5 - 3.00) * 1.04
                "2.0,  CONTINENTAL,   true,  0.00, FLAT3,  18.72",
                // heavy + express + FLAT3: ((9 + 25*2.5 + 10) * 1.5 - 3) * 1.04
                "25,   CONTINENTAL,   true,  0.00, FLAT3,  124.02"
        })
        void computesExpectedQuote(String weight, Zone zone, boolean express,
                                   String subtotal, String promo, String expected) {
            assertMoney(expected, quote(weight, zone, express, subtotal, promo));
        }

        @Test
        void nullPromoCodeMeansNoDiscount() {
            assertMoney("6.45", quote("1.0", Zone.DOMESTIC, false, "10.00", null));
        }

        @Test
        void zeroSubtotalIsAllowed() {
            assertMoney("6.45", quote("1.0", Zone.DOMESTIC, false, "0", null));
        }

        @Test
        void calculatorIsStatelessAcrossCalls() {
            BigDecimal first = quote("2.0", Zone.CONTINENTAL, true, "0.00", "SHIP10");
            BigDecimal second = quote("2.0", Zone.CONTINENTAL, true, "0.00", "SHIP10");
            assertEquals(first, second);
        }
    }

    @Nested
    @DisplayName("Free shipping")
    class FreeShipping {

        @ParameterizedTest
        @ValueSource(strings = {"75.00", "75", "75.01", "1000"})
        void domesticNonExpressAtOrAboveThresholdIsFree(String subtotal) {
            assertMoney("0.00", quote("5.0", Zone.DOMESTIC, false, subtotal, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"74.99", "74.999", "0"})
        void domesticBelowThresholdIsCharged(String subtotal) {
            assertMoney("6.45", quote("1.0", Zone.DOMESTIC, false, subtotal, null));
        }

        @Test
        void promoCodeIsNotAppliedToFreeShipping() {
            assertMoney("0.00", quote("1.0", Zone.DOMESTIC, false, "75.00", "FLAT3"));
            assertMoney("0.00", quote("1.0", Zone.DOMESTIC, false, "75.00", "SHIP10"));
        }

        @Test
        void heavyParcelStillFree() {
            assertMoney("0.00", quote("30", Zone.DOMESTIC, false, "75.00", null));
        }

        @Test
        void domesticExpressIsNeverFree() {
            assertMoney("9.67", quote("1.0", Zone.DOMESTIC, true, "100.00", null));
        }

        @Test
        void continentalIsNeverFree() {
            assertMoney("14.56", quote("2.0", Zone.CONTINENTAL, false, "100.00", null));
        }

        @Test
        void internationalIsNeverFree() {
            assertMoney("30.42", quote("3.0", Zone.INTERNATIONAL, false, "100.00", null));
        }
    }

    @Nested
    @DisplayName("Chargeable weight")
    class ChargeableWeight {

        @ParameterizedTest(name = "{0} kg -> {1} kg")
        @CsvSource({
                "0.1,   0.5",
                "0.001, 0.5",
                "0.5,   0.5",
                "0.51,  1.0",
                "1.2,   1.5",
                "1.5,   1.5",
                "1.51,  2.0",
                "20.01, 20.5",
                "29.9,  30.0",
                "30,    30"
        })
        void roundsUpToNextHalfKilogram(String weight, String expected) {
            BigDecimal actual = ShippingCostCalculator.chargeableWeight(new BigDecimal(weight));
            assertEquals(0, new BigDecimal(expected).compareTo(actual),
                    () -> "expected " + expected + " but was " + actual);
        }

        @ParameterizedTest(name = "{0} kg DOMESTIC -> {1}")
        @CsvSource({
                "0.1,   5.82",
                "0.001, 5.82",
                "0.5,   5.82",
                "0.6,   6.45",
                "1.2,   7.07",
                "1.5,   7.07",
                "1.51,  7.70"
        })
        void quoteUsesChargeableWeight(String weight, String expected) {
            assertMoney(expected, quote(weight, Zone.DOMESTIC, false, "0.00", null));
        }
    }

    @Nested
    @DisplayName("Heavy surcharge")
    class HeavySurcharge {

        @Test
        void exactlyTwentyKgHasNoSurcharge() {
            // (5 + 20 * 1.2) * 1.04
            assertMoney("30.16", quote("20", Zone.DOMESTIC, false, "0.00", null));
            assertMoney("30.16", quote("20.000", Zone.DOMESTIC, false, "0.00", null));
        }

        @Test
        void justOverTwentyKgHasSurchargeBasedOnActualWeight() {
            // (5 + 20.5 * 1.2 + 10) * 1.04
            assertMoney("41.18", quote("20.01", Zone.DOMESTIC, false, "0.00", null));
            assertMoney("41.18", quote("20.5", Zone.DOMESTIC, false, "0.00", null));
        }

        @Test
        void maximumWeightDomestic() {
            assertMoney("53.04", quote("30", Zone.DOMESTIC, false, "0.00", null));
        }

        @Test
        void maximumWeightInternational() {
            assertMoney("174.20", quote("30", Zone.INTERNATIONAL, false, "0.00", null));
            assertMoney("156.78", quote("30", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
        }

        @Test
        void surchargeIsAddedBeforeExpressMultiplier() {
            // (9 + 25 * 2.5 + 10) * 1.5 * 1.04
            assertMoney("127.14", quote("25", Zone.CONTINENTAL, true, "0.00", null));
            // (5 + 25 * 1.2 + 10) * 1.5 * 1.04
            assertMoney("70.20", quote("25", Zone.DOMESTIC, true, "0.00", null));
        }
    }

    @Nested
    @DisplayName("Rounding")
    class Rounding {

        @Test
        void halfEvenRoundsDownWhenPrecedingDigitIsEven() {
            // (15 + 7.5 * 4.75) * 0.90 * 1.04 = 47.385 -> 47.38
            assertMoney("47.38", quote("7.5", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
            assertMoney("47.38", quote("7.1", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
            // (15 + 17.5 * 4.75) * 0.90 * 1.04 = 91.845 -> 91.84
            assertMoney("91.84", quote("17.5", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
        }

        @Test
        void halfEvenRoundsUpWhenPrecedingDigitIsOdd() {
            // (15 + 2.5 * 4.75) * 0.90 * 1.04 = 25.155 -> 25.16
            assertMoney("25.16", quote("2.5", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
            // (15 + 12.5 * 4.75) * 0.90 * 1.04 = 69.615 -> 69.62
            assertMoney("69.62", quote("12.5", Zone.INTERNATIONAL, false, "0.00", "SHIP10"));
        }

        @Test
        void exactResultsAreStillScaleTwo() {
            assertMoney("11.44", quote("2.0", Zone.CONTINENTAL, false, "0.00", "FLAT3"));
            assertMoney("174.20", quote("30", Zone.INTERNATIONAL, false, "0.00", null));
        }
    }

    @Nested
    @DisplayName("Validation and error handling")
    class Validation {

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.00", "-0.1", "-5", "30.01", "30.0001", "31", "100"})
        void invalidWeightThrowsIllegalArgument(String weight) {
            assertThrows(IllegalArgumentException.class,
                    () -> quote(weight, Zone.DOMESTIC, false, "0.00", null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"30", "30.0", "30.000"})
        void maximumWeightIsAccepted(String weight) {
            assertMoney("53.04", quote(weight, Zone.DOMESTIC, false, "0.00", null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-0.01", "-1", "-100.00"})
        void negativeSubtotalThrowsIllegalArgument(String subtotal) {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1.0", Zone.DOMESTIC, false, subtotal, null));
        }

        @Test
        void internationalExpressThrowsUnsupportedOperation() {
            UnsupportedOperationException ex = assertThrows(UnsupportedOperationException.class,
                    () -> quote("1.0", Zone.INTERNATIONAL, true, "0.00", null));
            assertEquals("express is not available internationally", ex.getMessage());
        }

        @ParameterizedTest
        @EnumSource(value = Zone.class, names = {"DOMESTIC", "CONTINENTAL"})
        void expressIsAllowedOutsideInternational(Zone zone) {
            BigDecimal result = quote("1.0", zone, true, "0.00", null);
            assertEquals(2, result.scale());
        }

        @ParameterizedTest
        @ValueSource(strings = {"ship10", "Ship10", "flat3", "Flat3", "SHIP10 ", " FLAT3", "", "SHIP20", "FREE"})
        void unknownOrWrongCasePromoCodeThrowsIllegalArgument(String promo) {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1.0", Zone.DOMESTIC, false, "0.00", promo));
        }

        @Test
        void unknownPromoCodeThrowsEvenWhenShippingWouldBeFree() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1.0", Zone.DOMESTIC, false, "100.00", "ship10"));
        }

        @Test
        void invalidWeightThrowsEvenWhenShippingWouldBeFree() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("31", Zone.DOMESTIC, false, "100.00", null));
        }

        @Test
        void invalidWeightIsReportedBeforeInternationalExpress() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("0", Zone.INTERNATIONAL, true, "0.00", null));
        }

        @Test
        void internationalExpressIsReportedBeforeUnknownPromo() {
            assertThrows(UnsupportedOperationException.class,
                    () -> quote("1.0", Zone.INTERNATIONAL, true, "0.00", "BOGUS"));
        }

        @Test
        void nullWeightThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(null, Zone.DOMESTIC, false, BigDecimal.ZERO, null));
            assertEquals("weightKg", ex.getMessage());
        }

        @Test
        void nullZoneThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(BigDecimal.ONE, null, false, BigDecimal.ZERO, null));
            assertEquals("zone", ex.getMessage());
        }

        @Test
        void nullSubtotalThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(BigDecimal.ONE, Zone.DOMESTIC, false, null, null));
            assertEquals("orderSubtotal", ex.getMessage());
        }
    }
}
