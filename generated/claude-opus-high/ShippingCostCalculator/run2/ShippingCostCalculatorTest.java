package edu.neu.testgen;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calc;

    private static final BigDecimal SMALL_SUBTOTAL = new BigDecimal("10.00");

    @BeforeEach
    void setUp() {
        calc = new ShippingCostCalculator();
    }

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    // ------------------------------------------------------------------
    // chargeableWeight
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("chargeableWeight")
    class ChargeableWeight {

        @ParameterizedTest(name = "{0} kg -> {1} kg")
        @CsvSource({
                "1.2, 1.5",
                "1.5, 1.5",
                "0.1, 0.5",
                "0.001, 0.5",
                "0.5, 0.5",
                "0.51, 1.0",
                "1.0, 1.0",
                "2, 2.0",
                "19.99, 20.0",
                "20.01, 20.5",
                "29.9, 30.0",
                "30, 30.0"
        })
        void roundsUpToNextHalfKilogram(String input, String expected) {
            BigDecimal actual = ShippingCostCalculator.chargeableWeight(bd(input));
            assertEquals(0, bd(expected).compareTo(actual),
                    () -> "expected " + expected + " but was " + actual);
        }
    }

    // ------------------------------------------------------------------
    // Normal behavior
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Normal pricing")
    class NormalPricing {

        @ParameterizedTest(name = "{0} kg, {1}, express={2}, subtotal={3}, promo={4} -> {5}")
        @CsvSource({
                // weight, zone, express, subtotal, promo, expected
                "1.2,   DOMESTIC,      false, 10.00, , 7.07",
                "1.0,   DOMESTIC,      false, 10.00, , 6.45",
                "0.1,   DOMESTIC,      false, 10.00, , 5.82",
                "0.001, DOMESTIC,      false, 10.00, , 5.82",
                "2.0,   DOMESTIC,      false, 74.99, , 7.70",
                "2.0,   CONTINENTAL,   false, 10.00, , 14.56",
                "2.0,   CONTINENTAL,   false, 100.00, , 14.56",
                "3.3,   INTERNATIONAL, false, 10.00, , 32.89",
                "3.3,   INTERNATIONAL, false, 500.00, , 32.89",
                "2.0,   DOMESTIC,      true,  10.00, , 11.54",
                "2.0,   CONTINENTAL,   true,  10.00, , 21.84",
                "1.0,   DOMESTIC,      false, 10.00, SHIP10, 5.80",
                "1.0,   DOMESTIC,      false, 10.00, FLAT3, 3.33",
                "0.5,   DOMESTIC,      false, 10.00, FLAT3, 2.70",
                "1.0,   DOMESTIC,      true,  10.00, FLAT3, 6.55",
                "25,    CONTINENTAL,   true,  10.00, FLAT3, 124.02",
                "30,    INTERNATIONAL, false, 10.00, SHIP10, 156.78"
        })
        void quotesExpectedCost(String weight, ShippingCostCalculator.Zone zone, boolean express,
                                String subtotal, String promo, String expected) {
            BigDecimal result = calc.quote(bd(weight), zone, express, bd(subtotal), promo);
            assertEquals(bd(expected), result);
        }

        @Test
        void expressDomesticIsNotFreeEvenAboveThreshold() {
            BigDecimal result = calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    true, bd("100.00"), null);
            assertEquals(bd("11.54"), result);
        }

        @Test
        void flat3IsAppliedAfterExpressAndBeforeFuel() {
            // (5.00 + 1.0*1.20) * 1.5 = 9.30; -3.00 = 6.30; *1.04 = 6.552 -> 6.55
            BigDecimal result = calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    true, SMALL_SUBTOTAL, "FLAT3");
            assertEquals(bd("6.55"), result);
        }

        @Test
        void zeroSubtotalIsAllowed() {
            BigDecimal result = calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, BigDecimal.ZERO, null);
            assertEquals(bd("6.45"), result);
        }

        @Test
        void sameInputsGiveSameResult() {
            BigDecimal a = calc.quote(bd("3.3"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, SMALL_SUBTOTAL, "SHIP10");
            BigDecimal b = calc.quote(bd("3.3"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, SMALL_SUBTOTAL, "SHIP10");
            assertEquals(a, b);
        }
    }

    // ------------------------------------------------------------------
    // Heavy surcharge and weight boundaries
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Weight boundaries and heavy surcharge")
    class WeightBoundaries {

        @Test
        void exactlyTwentyKgHasNoHeavySurcharge() {
            // 5.00 + 20*1.20 = 29.00; *1.04 = 30.16
            BigDecimal result = calc.quote(bd("20.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, SMALL_SUBTOTAL, null);
            assertEquals(bd("30.16"), result);
        }

        @Test
        void justOverTwentyKgHasHeavySurcharge() {
            // chargeable 20.5: 5.00 + 24.60 = 29.60; +10 = 39.60; *1.04 = 41.184 -> 41.18
            BigDecimal result = calc.quote(bd("20.1"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, SMALL_SUBTOTAL, null);
            assertEquals(bd("41.18"), result);
        }

        @Test
        void continentalJustOverTwentyKg() {
            // chargeable 20.5: 9.00 + 51.25 = 60.25; +10 = 70.25; *1.04 = 73.06
            BigDecimal result = calc.quote(bd("20.01"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, SMALL_SUBTOTAL, null);
            assertEquals(bd("73.06"), result);
        }

        @Test
        void continentalExpressAtTwentyKg() {
            // 9.00 + 50.00 = 59.00; *1.5 = 88.50; *1.04 = 92.04
            BigDecimal result = calc.quote(bd("20"), ShippingCostCalculator.Zone.CONTINENTAL,
                    true, SMALL_SUBTOTAL, null);
            assertEquals(bd("92.04"), result);
        }

        @Test
        void maximumWeightIsAccepted() {
            // 5.00 + 36.00 = 41.00; +10 = 51.00; *1.04 = 53.04
            BigDecimal result = calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, SMALL_SUBTOTAL, null);
            assertEquals(bd("53.04"), result);
        }

        @Test
        void maximumWeightWithTrailingZerosIsAccepted() {
            BigDecimal result = calc.quote(bd("30.000"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, SMALL_SUBTOTAL, null);
            assertEquals(bd("53.04"), result);
        }
    }

    // ------------------------------------------------------------------
    // Free shipping
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Free shipping")
    class FreeShipping {

        @ParameterizedTest
        @ValueSource(strings = {"75.00", "75", "75.000", "75.01", "1000"})
        void domesticNonExpressAtOrAboveThresholdIsFree(String subtotal) {
            BigDecimal result = calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd(subtotal), null);
            assertEquals(bd("0.00"), result);
            assertEquals(2, result.scale());
        }

        @Test
        void justBelowThresholdIsNotFree() {
            BigDecimal result = calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd("74.99"), null);
            assertEquals(bd("7.70"), result);
        }

        @Test
        void freeShippingIgnoresPromoCode() {
            assertEquals(bd("0.00"), calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd("75.00"), "SHIP10"));
            assertEquals(bd("0.00"), calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd("75.00"), "FLAT3"));
        }

        @Test
        void freeShippingIgnoresHeavySurcharge() {
            BigDecimal result = calc.quote(bd("25"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd("80.00"), null);
            assertEquals(bd("0.00"), result);
        }

        @ParameterizedTest
        @EnumSource(value = ShippingCostCalculator.Zone.class, names = {"CONTINENTAL", "INTERNATIONAL"})
        void nonDomesticZonesAreNeverFree(ShippingCostCalculator.Zone zone) {
            BigDecimal result = calc.quote(bd("1.0"), zone, false, bd("500.00"), null);
            assertTrue(result.signum() > 0, "expected a positive cost but was " + result);
        }

        @Test
        void validationHappensBeforeFreeShipping() {
            assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                            false, bd("100.00"), "BOGUS"));
            assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd("31"), ShippingCostCalculator.Zone.DOMESTIC,
                            false, bd("100.00"), null));
        }
    }

    // ------------------------------------------------------------------
    // Rounding and scale
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Rounding")
    class Rounding {

        @Test
        void halfEvenRoundsDownWhenPrecedingDigitIsEven() {
            // 15.00 + 7.5*4.75 = 50.625; *0.90 = 45.5625; *1.04 = 47.385 -> 47.38 (HALF_EVEN)
            BigDecimal result = calc.quote(bd("7.5"), ShippingCostCalculator.Zone.INTERNATIONAL,
                    false, SMALL_SUBTOTAL, "SHIP10");
            assertEquals(bd("47.38"), result);
        }

        @Test
        void halfEvenRoundsUpWhenPrecedingDigitIsOdd() {
            // 15.00 + 2.5*4.75 = 26.875; *0.90 = 24.1875; *1.04 = 25.155 -> 25.16 (HALF_EVEN)
            BigDecimal result = calc.quote(bd("2.5"), ShippingCostCalculator.Zone.INTERNATIONAL,
                    false, SMALL_SUBTOTAL, "SHIP10");
            assertEquals(bd("25.16"), result);
        }

        @ParameterizedTest
        @EnumSource(ShippingCostCalculator.Zone.class)
        void resultAlwaysHasScaleTwo(ShippingCostCalculator.Zone zone) {
            BigDecimal result = calc.quote(bd("2"), zone, false, SMALL_SUBTOTAL, null);
            assertEquals(2, result.scale());
        }

        @Test
        void wholeNumberResultStillHasScaleTwo() {
            // 9.00 + 2.0*2.50 = 14.00; *1.04 = 14.56 ; check a value whose cents end in zero
            BigDecimal result = calc.quote(bd("2.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, bd("74.99"), null);
            assertEquals("7.70", result.toPlainString());
        }
    }

    // ------------------------------------------------------------------
    // Error handling
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Error handling")
    class ErrorHandling {

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.00", "-0.1", "-5", "30.01", "30.5", "100"})
        void invalidWeightThrowsIllegalArgument(String weight) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd(weight), ShippingCostCalculator.Zone.DOMESTIC,
                            false, SMALL_SUBTOTAL, null));
            assertTrue(ex.getMessage().contains("weight"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-0.01", "-1", "-100.00"})
        void negativeSubtotalThrowsIllegalArgument(String subtotal) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                            false, bd(subtotal), null));
            assertTrue(ex.getMessage().contains("subtotal"));
        }

        @Test
        void internationalExpressThrowsUnsupportedOperation() {
            assertThrows(UnsupportedOperationException.class,
                    () -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                            true, SMALL_SUBTOTAL, null));
        }

        @Test
        void internationalExpressWithPromoStillThrowsUnsupportedOperation() {
            assertThrows(UnsupportedOperationException.class,
                    () -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                            true, SMALL_SUBTOTAL, "SHIP10"));
        }

        @Test
        void weightValidationPrecedesExpressCheck() {
            assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd("0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                            true, SMALL_SUBTOTAL, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ship10", "Ship10", "flat3", "Flat3", "", " SHIP10", "FLAT3 ", "SHIP20", "FREE"})
        void unknownOrWrongCasePromoCodeThrowsIllegalArgument(String promo) {
            IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                    () -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                            false, SMALL_SUBTOTAL, promo));
            assertTrue(ex.getMessage().contains("promo"));
        }

        @Test
        void nullPromoCodeMeansNoCode() {
            assertDoesNotThrow(() -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, SMALL_SUBTOTAL, null));
        }

        @Test
        void nullWeightThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calc.quote(null, ShippingCostCalculator.Zone.DOMESTIC,
                            false, SMALL_SUBTOTAL, null));
            assertEquals("weightKg", ex.getMessage());
        }

        @Test
        void nullZoneThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calc.quote(bd("1.0"), null, false, SMALL_SUBTOTAL, null));
            assertEquals("zone", ex.getMessage());
        }

        @Test
        void nullSubtotalThrowsNullPointer() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                            false, null, null));
            assertEquals("orderSubtotal", ex.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Constants
    // ------------------------------------------------------------------

    @Test
    void packageVisibleConstantsHaveDocumentedValues() {
        assertEquals(0, bd("30").compareTo(ShippingCostCalculator.MAX_WEIGHT_KG));
        assertEquals(0, bd("20").compareTo(ShippingCostCalculator.HEAVY_THRESHOLD_KG));
        assertEquals(0, bd("75.00").compareTo(ShippingCostCalculator.FREE_SHIPPING_THRESHOLD));
    }
}
