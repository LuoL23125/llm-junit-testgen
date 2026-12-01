package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calc;

    @BeforeEach
    void setUp() {
        calc = new ShippingCostCalculator();
    }

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    private BigDecimal quote(String weight, Zone zone, boolean express, String subtotal, String promo) {
        return calc.quote(bd(weight), zone, express, bd(subtotal), promo);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertEquals(bd(expected), actual, "value and scale must match");
        assertEquals(2, actual.scale());
    }

    @Nested
    @DisplayName("Normal behavior")
    class Normal {

        @ParameterizedTest(name = "{0} kg {1} -> {2}")
        @CsvSource({
                "2,    DOMESTIC,      7.70",
                "2,    CONTINENTAL,   14.56",
                "2,    INTERNATIONAL, 25.48",
                "1.2,  DOMESTIC,      7.07",
                "1.5,  DOMESTIC,      7.07",
                "0.1,  DOMESTIC,      5.82",
                "0.0001, DOMESTIC,    5.82"
        })
        void standardQuotes(String weight, Zone zone, String expected) {
            assertMoney(expected, quote(weight, zone, false, "0", null));
        }

        @Test
        void expressDomestic() {
            assertMoney("11.54", quote("2", Zone.DOMESTIC, true, "0", null));
        }

        @Test
        void expressContinental() {
            assertMoney("21.84", quote("2", Zone.CONTINENTAL, true, "0", null));
        }

        @Test
        void ship10Promo() {
            assertMoney("13.10", quote("2", Zone.CONTINENTAL, false, "0", "SHIP10"));
        }

        @Test
        void flat3Promo() {
            assertMoney("11.44", quote("2", Zone.CONTINENTAL, false, "0", "FLAT3"));
        }

        @Test
        void flat3IsAppliedAfterExpress() {
            // (5.00 + 2*1.20) * 1.5 - 3.00 = 8.10; * 1.04 = 8.424
            assertMoney("8.42", quote("2", Zone.DOMESTIC, true, "0", "FLAT3"));
        }

        @Test
        void heavyExpressAndShip10Combined() {
            // (9 + 25*2.5 + 10) * 1.5 * 0.9 * 1.04 = 114.426
            assertMoney("114.43", quote("25", Zone.CONTINENTAL, true, "0", "SHIP10"));
        }

        @Test
        void maximumWeightInternational() {
            assertMoney("174.20", quote("30", Zone.INTERNATIONAL, false, "0", null));
        }
    }

    @Nested
    @DisplayName("Free shipping")
    class FreeShipping {

        @ParameterizedTest
        @ValueSource(strings = {"75.00", "75", "75.01", "1000"})
        void domesticNonExpressAtOrAboveThresholdIsFree(String subtotal) {
            assertMoney("0.00", quote("2", Zone.DOMESTIC, false, subtotal, null));
        }

        @Test
        void justBelowThresholdIsCharged() {
            assertMoney("7.70", quote("2", Zone.DOMESTIC, false, "74.99", null));
        }

        @Test
        void freeShippingIgnoresPromoCode() {
            assertMoney("0.00", quote("2", Zone.DOMESTIC, false, "80", "SHIP10"));
            assertMoney("0.00", quote("2", Zone.DOMESTIC, false, "80", "FLAT3"));
        }

        @Test
        void freeShippingIgnoresHeavySurcharge() {
            assertMoney("0.00", quote("25", Zone.DOMESTIC, false, "100", null));
        }

        @Test
        void expressDomesticIsNotFree() {
            assertMoney("11.54", quote("2", Zone.DOMESTIC, true, "100", null));
        }

        @Test
        void continentalIsNotFree() {
            assertMoney("14.56", quote("2", Zone.CONTINENTAL, false, "100", null));
        }

        @Test
        void internationalIsNotFree() {
            assertMoney("25.48", quote("2", Zone.INTERNATIONAL, false, "100", null));
        }
    }

    @Nested
    @DisplayName("Heavy surcharge and chargeable weight")
    class Heavy {

        @Test
        void exactlyTwentyKgIsNotHeavy() {
            assertMoney("30.16", quote("20", Zone.DOMESTIC, false, "0", null));
        }

        @Test
        void justUnderTwentyRoundsToTwentyWithoutSurcharge() {
            assertMoney("30.16", quote("19.9", Zone.DOMESTIC, false, "0", null));
        }

        @Test
        void aboveTwentyKgIsHeavy() {
            // (5 + 20.5*1.2 + 10) * 1.04 = 41.184
            assertMoney("41.18", quote("20.1", Zone.DOMESTIC, false, "0", null));
        }

        @Test
        void thirtyKgDomestic() {
            assertMoney("53.04", quote("30", Zone.DOMESTIC, false, "0", null));
        }

        @ParameterizedTest(name = "{0} -> {1}")
        @CsvSource({
                "1.2,  1.5",
                "1.5,  1.5",
                "0.1,  0.5",
                "0.5,  0.5",
                "2,    2.0",
                "2.01, 2.5",
                "29.9, 30.0"
        })
        void chargeableWeightRoundsUpToHalfKg(String weight, String expected) {
            assertEquals(0, bd(expected).compareTo(ShippingCostCalculator.chargeableWeight(bd(weight))));
        }
    }

    @Nested
    @DisplayName("Rounding")
    class Rounding {

        @Test
        void halfEvenRoundsDownWhenPrecedingDigitIsEven() {
            // (15 + 7.5*4.75) * 0.9 * 1.04 = 47.385 -> 47.38
            assertMoney("47.38", quote("7.5", Zone.INTERNATIONAL, false, "0", "SHIP10"));
        }

        @Test
        void halfEvenRoundsUpWhenPrecedingDigitIsOdd() {
            // (15 + 2.5*4.75) * 0.9 * 1.04 = 25.155 -> 25.16
            assertMoney("25.16", quote("2.5", Zone.INTERNATIONAL, false, "0", "SHIP10"));
        }

        @Test
        void resultAlwaysHasScaleTwo() {
            assertEquals(2, quote("30", Zone.INTERNATIONAL, false, "0", null).scale());
            assertEquals(2, quote("1", Zone.DOMESTIC, false, "100", null).scale());
        }
    }

    @Nested
    @DisplayName("Validation and error handling")
    class Errors {

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.00", "-1", "-0.01", "30.01", "31", "100"})
        void invalidWeightThrows(String weight) {
            assertThrows(IllegalArgumentException.class,
                    () -> quote(weight, Zone.DOMESTIC, false, "0", null));
        }

        @Test
        void negativeSubtotalThrows() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1", Zone.DOMESTIC, false, "-0.01", null));
        }

        @Test
        void zeroSubtotalIsAllowed() {
            assertMoney("7.70", quote("2", Zone.DOMESTIC, false, "0.00", null));
        }

        @Test
        void internationalExpressThrows() {
            assertThrows(UnsupportedOperationException.class,
                    () -> quote("1", Zone.INTERNATIONAL, true, "0", null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ship10", "flat3", "Ship10", "", " SHIP10", "BOGUS", "FLAT30"})
        void unknownPromoCodeThrows(String promo) {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1", Zone.DOMESTIC, false, "0", promo));
        }

        @Test
        void unknownPromoThrowsEvenWhenShippingWouldBeFree() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("1", Zone.DOMESTIC, false, "100", "nope"));
        }

        @Test
        void weightValidatedBeforeInternationalExpress() {
            assertThrows(IllegalArgumentException.class,
                    () -> quote("0", Zone.INTERNATIONAL, true, "0", null));
        }

        @Test
        void internationalExpressCheckedBeforePromoCode() {
            assertThrows(UnsupportedOperationException.class,
                    () -> quote("1", Zone.INTERNATIONAL, true, "0", "nope"));
        }

        @Test
        void nullWeightThrowsNpe() {
            assertThrows(NullPointerException.class,
                    () -> calc.quote(null, Zone.DOMESTIC, false, bd("0"), null));
        }

        @Test
        void nullZoneThrowsNpe() {
            assertThrows(NullPointerException.class,
                    () -> calc.quote(bd("1"), null, false, bd("0"), null));
        }

        @Test
        void nullSubtotalThrowsNpe() {
            assertThrows(NullPointerException.class,
                    () -> calc.quote(bd("1"), Zone.DOMESTIC, false, null, null));
        }
    }
}
