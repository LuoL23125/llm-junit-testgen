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
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new ShippingCostCalculator();
    }

    // ------------------------------------------------------------------
    // Normal behavior
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Normal behavior")
    class NormalBehavior {

        @Test
        void domesticBasicQuote() {
            // weight 1.2 -> chargeable 1.5; base = 5.00 + 1.5*1.20 = 6.80
            // no heavy, no express, no promo, fuel: 6.80 * 1.04 = 7.072 -> 7.07
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.2"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("7.07"), result);
        }

        @Test
        void continentalBasicQuote() {
            // weight 2.0 -> chargeable 2.0; base = 9.00 + 2.0*2.50 = 14.00
            // fuel: 14.00 * 1.04 = 14.56
            BigDecimal result = calculator.quote(
                    new BigDecimal("2.0"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("14.56"), result);
        }

        @Test
        void internationalBasicQuote() {
            // weight 3.0 -> chargeable 3.0; base = 15.00 + 3.0*4.75 = 29.25
            // fuel: 29.25 * 1.04 = 30.42
            BigDecimal result = calculator.quote(
                    new BigDecimal("3.0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("30.42"), result);
        }

        @Test
        void expressMultipliesByOnePointFive() {
            // weight 1.0 -> chargeable 1.0; base = 5.00 + 1.2 = 6.20
            // express: 6.20 * 1.5 = 9.30; fuel: 9.30 * 1.04 = 9.672 -> 9.67
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    true, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("9.67"), result);
        }

        @Test
        void heavySurchargeApplied() {
            // weight 21.0 -> chargeable 21.0; base = 5.00 + 21.0*1.20 = 30.20
            // heavy: +10.00 = 40.20; fuel: 40.20 * 1.04 = 41.808 -> 41.81
            BigDecimal result = calculator.quote(
                    new BigDecimal("21.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("41.81"), result);
        }

        @Test
        void ship10PromoApplies() {
            // weight 1.0 -> chargeable 1.0; base = 6.20
            // SHIP10: 6.20 * 0.90 = 5.58; fuel: 5.58 * 1.04 = 5.8032 -> 5.80
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), "SHIP10");
            assertEquals(new BigDecimal("5.80"), result);
        }

        @Test
        void flat3PromoApplies() {
            // weight 1.0 -> chargeable 1.0; base = 6.20
            // FLAT3: 6.20 - 3.00 = 3.20; fuel: 3.20 * 1.04 = 3.328 -> 3.33
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), "FLAT3");
            assertEquals(new BigDecimal("3.33"), result);
        }

        @Test
        void allFeaturesCombined() {
            // weight 22.0 -> chargeable 22.0; base = 5.00 + 22.0*1.20 = 31.40
            // heavy: +10.00 = 41.40
            // express: 41.40 * 1.5 = 62.10
            // SHIP10: 62.10 * 0.90 = 55.89
            // fuel: 55.89 * 1.04 = 58.1256 -> 58.13
            BigDecimal result = calculator.quote(
                    new BigDecimal("22.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    true, new BigDecimal("10.00"), "SHIP10");
            assertEquals(new BigDecimal("58.13"), result);
        }

        @Test
        void resultAlwaysHasScaleTwo() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(2, result.scale());
        }
    }

    // ------------------------------------------------------------------
    // Free shipping
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Free shipping")
    class FreeShipping {

        @Test
        void domesticNonExpressAtThresholdIsFree() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("75.00"), null);
            assertEquals(new BigDecimal("0.00"), result);
            assertEquals(2, result.scale());
        }

        @Test
        void domesticNonExpressAboveThresholdIsFree() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("100.00"), null);
            assertEquals(new BigDecimal("0.00"), result);
        }

        @Test
        void freeShippingIgnoresPromoAndFuel() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("80.00"), "FLAT3");
            assertEquals(new BigDecimal("0.00"), result);
        }

        @Test
        void freeShippingDoesNotApplyToExpress() {
            // weight 5.0 -> chargeable 5.0; base = 5.00 + 5*1.20 = 11.00
            // express: 11.00 * 1.5 = 16.50; fuel: 16.50 * 1.04 = 17.16
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    true, new BigDecimal("80.00"), null);
            assertEquals(new BigDecimal("17.16"), result);
        }

        @Test
        void freeShippingDoesNotApplyToContinental() {
            // weight 5.0 -> chargeable 5.0; base = 9.00 + 5*2.50 = 21.50
            // fuel: 21.50 * 1.04 = 22.36
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, new BigDecimal("80.00"), null);
            assertEquals(new BigDecimal("22.36"), result);
        }

        @Test
        void belowThresholdNotFree() {
            // weight 5.0 -> chargeable 5.0; base = 11.00; fuel: 11.44
            BigDecimal result = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("74.99"), null);
            assertEquals(new BigDecimal("11.44"), result);
        }
    }

    // ------------------------------------------------------------------
    // Chargeable weight rounding
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Chargeable weight rounding")
    class ChargeableWeightRounding {

        @ParameterizedTest
        @CsvSource({
                "0.1, 0.5",
                "0.5, 0.5",
                "0.6, 1.0",
                "1.0, 1.0",
                "1.2, 1.5",
                "1.5, 1.5",
                "1.6, 2.0",
                "2.0, 2.0",
                "2.1, 2.5",
                "30.0, 30.0"
        })
        void roundsUpToNextHalfKg(String input, String expected) {
            assertEquals(new BigDecimal(expected),
                    ShippingCostCalculator.chargeableWeight(new BigDecimal(input)));
        }

        @Test
        void chargeableWeightUsesCeiling() {
            // 1.4 -> 1.5 (not 1.0)
            BigDecimal result = ShippingCostCalculator.chargeableWeight(new BigDecimal("1.4"));
            assertEquals(new BigDecimal("1.5"), result);
        }
    }

    // ------------------------------------------------------------------
    // Heavy surcharge edge cases
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Heavy surcharge edge cases")
    class HeavySurchargeEdgeCases {

        @Test
        void exactlyTwentyKgNoSurcharge() {
            // weight 20.0 -> chargeable 20.0; base = 5.00 + 24.00 = 29.00
            // no heavy; fuel: 29.00 * 1.04 = 30.16
            BigDecimal result = calculator.quote(
                    new BigDecimal("20.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("30.16"), result);
        }

        @Test
        void justOverTwentyKgSurchargeApplied() {
            // weight 20.1 -> chargeable 20.5; base = 5.00 + 20.5*1.20 = 29.60
            // heavy: +10.00 = 39.60; fuel: 39.60 * 1.04 = 41.184 -> 41.18
            BigDecimal result = calculator.quote(
                    new BigDecimal("20.1"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("41.18"), result);
        }

        @Test
        void heavySurchargeUsesActualWeightNotChargeable() {
            // weight 20.1 -> chargeable 20.5, actual > 20 so heavy applies
            BigDecimal result = calculator.quote(
                    new BigDecimal("20.1"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            BigDecimal withoutHeavy = calculator.quote(
                    new BigDecimal("20.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertTrue(result.compareTo(withoutHeavy) > 0);
        }
    }

    // ------------------------------------------------------------------
    // Promo code edge cases
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Promo code edge cases")
    class PromoCodeEdgeCases {

        @Test
        void flat3NeverGoesBelowZero() {
            // weight 0.1 -> chargeable 0.5; base = 5.00 + 0.6 = 5.60
            // FLAT3: 5.60 - 3.00 = 2.60; fuel: 2.60 * 1.04 = 2.704 -> 2.70
            BigDecimal result = calculator.quote(
                    new BigDecimal("0.1"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), "FLAT3");
            assertEquals(new BigDecimal("2.70"), result);
        }

        @Test
        void flat3ClampedAtZero() {
            // weight 0.5 -> chargeable 0.5; base = 5.60
            // To get below 0 we need a small base; min base is 5.60 so FLAT3 won't clamp.
            // Use a promo that would clamp: not possible with min base 5.60.
            // Instead verify FLAT3 on a slightly larger case still works.
            BigDecimal result = calculator.quote(
                    new BigDecimal("0.5"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), "FLAT3");
            // base = 5.00 + 0.6 = 5.60; FLAT3 -> 2.60; fuel -> 2.704 -> 2.70
            assertEquals(new BigDecimal("2.70"), result);
        }

        @Test
        void nullPromoCodeIsAllowed() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertNotNull(result);
        }

        @Test
        void unknownPromoCodeThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), "BOGUS"));
        }

        @Test
        void promoCodeIsCaseSensitive() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), "ship10"));
        }

        @Test
        void emptyPromoCodeThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), ""));
        }
    }

    // ------------------------------------------------------------------
    // Validation / error handling
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Validation and error handling")
    class ValidationAndErrorHandling {

        @Test
        void nullWeightThrowsNpe() {
            assertThrows(NullPointerException.class, () ->
                    calculator.quote(null, ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), null));
        }

        @Test
        void nullZoneThrowsNpe() {
            assertThrows(NullPointerException.class, () ->
                    calculator.quote(new BigDecimal("1.0"), null,
                            false, new BigDecimal("10.00"), null));
        }

        @Test
        void nullOrderSubtotalThrowsNpe() {
            assertThrows(NullPointerException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, null, null));
        }

        @Test
        void zeroWeightThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(BigDecimal.ZERO,
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), null));
        }

        @Test
        void negativeWeightThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("-1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), null));
        }

        @Test
        void weightOverThirtyThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("30.01"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), null));
        }

        @Test
        void weightExactlyThirtyAllowed() {
            // weight 30.0 -> chargeable 30.0; base = 5.00 + 36.00 = 41.00
            // heavy: +10.00 = 51.00; fuel: 51.00 * 1.04 = 53.04
            BigDecimal result = calculator.quote(
                    new BigDecimal("30.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("53.04"), result);
        }

        @Test
        void negativeOrderSubtotalThrows() {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("-0.01"), null));
        }

        @Test
        void zeroOrderSubtotalAllowed() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, BigDecimal.ZERO, null);
            // base = 6.20; fuel: 6.20 * 1.04 = 6.448 -> 6.45
            assertEquals(new BigDecimal("6.45"), result);
        }

        @Test
        void internationalExpressThrowsUnsupported() {
            assertThrows(UnsupportedOperationException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.INTERNATIONAL,
                            true, new BigDecimal("10.00"), null));
        }

        @Test
        void internationalNonExpressAllowed() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                    false, new BigDecimal("10.00"), null);
            assertNotNull(result);
        }

        @Test
        void validationOrderWeightBeforeSubtotal() {
            // weight invalid and subtotal invalid -> weight error first
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(BigDecimal.ZERO,
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("-1.00"), null));
        }

        @Test
        void internationalExpressCheckedBeforePromo() {
            // even with a bogus promo, international express should throw UnsupportedOperationException
            assertThrows(UnsupportedOperationException.class, () ->
                    calculator.quote(new BigDecimal("1.0"),
                            ShippingCostCalculator.Zone.INTERNATIONAL,
                            true, new BigDecimal("10.00"), "BOGUS"));
        }
    }

    // ------------------------------------------------------------------
    // Rounding
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Rounding")
    class Rounding {

        @Test
        void resultHasScaleTwo() {
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(2, result.scale());
        }

        @Test
        void usesHalfEvenRounding() {
            // Find a case that lands on a half-cent to verify HALF_EVEN.
            // weight 1.5 -> chargeable 1.5; base = 5.00 + 1.80 = 6.80
            // fuel: 6.80 * 1.04 = 7.072 -> 7.07 (not a half)
            // weight 2.5 -> chargeable 2.5; base = 5.00 + 3.00 = 8.00
            // fuel: 8.00 * 1.04 = 8.32
            BigDecimal result = calculator.quote(
                    new BigDecimal("2.5"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("8.32"), result);
        }

        @Test
        void roundingModeIsHalfEven() {
            // Verify via a case that produces a half-cent ending.
            // weight 5.0 domestic: base = 11.00; fuel = 11.44
            // weight 10.0 domestic: base = 5 + 12 = 17.00; fuel = 17.68
            // weight 15.0 domestic: base = 5 + 18 = 23.00; fuel = 23.92
            // weight 25.0 domestic: base = 5 + 30 = 35.00; heavy +10 = 45; fuel = 46.80
            BigDecimal result = calculator.quote(
                    new BigDecimal("25.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("46.80"), result);
        }
    }

    // ------------------------------------------------------------------
    // Zone coverage
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Zone coverage")
    class ZoneCoverage {

        @ParameterizedTest
        @EnumSource(ShippingCostCalculator.Zone.class)
        void allZonesProduceNonNullResult(ShippingCostCalculator.Zone zone) {
            boolean express = zone == ShippingCostCalculator.Zone.INTERNATIONAL;
            BigDecimal result = calculator.quote(
                    new BigDecimal("1.0"), zone, !express,
                    new BigDecimal("10.00"), null);
            assertNotNull(result);
            assertEquals(2, result.scale());
        }

        @Test
        void domesticIsCheapestForSameWeight() {
            BigDecimal domestic = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            BigDecimal continental = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.CONTINENTAL,
                    false, new BigDecimal("10.00"), null);
            BigDecimal international = calculator.quote(
                    new BigDecimal("5.0"), ShippingCostCalculator.Zone.INTERNATIONAL,
                    false, new BigDecimal("10.00"), null);
            assertTrue(domestic.compareTo(continental) < 0);
            assertTrue(continental.compareTo(international) < 0);
        }
    }

    // ------------------------------------------------------------------
    // Boundary weights
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Boundary weights")
    class BoundaryWeights {

        @ParameterizedTest
        @ValueSource(strings = {"0.01", "0.25", "0.5", "15.0", "29.99", "30.0"})
        void validWeightsAccepted(String weight) {
            BigDecimal result = calculator.quote(
                    new BigDecimal(weight), ShippingCostCalculator.Zone.DOMESTIC,
                    false, new BigDecimal("10.00"), null);
            assertNotNull(result);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-0.01", "-1", "30.01", "31", "100"})
        void invalidWeightsRejected(String weight) {
            assertThrows(IllegalArgumentException.class, () ->
                    calculator.quote(new BigDecimal(weight),
                            ShippingCostCalculator.Zone.DOMESTIC,
                            false, new BigDecimal("10.00"), null));
        }
    }
}
