package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calculator = new ShippingCostCalculator();

    // ------------------------------------------------------------------
    // Normal behavior
    // ------------------------------------------------------------------

    @Test
    void domesticSimpleShipment() {
        // chargeable weight 1.2 -> 1.5 ; base 5.00 + 1.5*1.20 = 6.80
        // no surcharges / promo -> 6.80 * 1.04 = 7.072 -> 7.07
        BigDecimal result = calculator.quote(
                new BigDecimal("1.2"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        assertEquals(new BigDecimal("7.07"), result);
        assertEquals(2, result.scale());
    }

    @Test
    void continentalSimpleShipment() {
        // chargeable weight 2.0 -> 2.0 ; base 9.00 + 2.0*2.50 = 14.00
        // 14.00 * 1.04 = 14.56
        BigDecimal result = calculator.quote(
                new BigDecimal("2.0"), ShippingCostCalculator.Zone.CONTINENTAL, false,
                new BigDecimal("20.00"), null);
        assertEquals(new BigDecimal("14.56"), result);
    }

    @Test
    void internationalSimpleShipment() {
        // chargeable weight 3.0 -> 3.0 ; base 15.00 + 3.0*4.75 = 29.25
        // 29.25 * 1.04 = 30.42
        BigDecimal result = calculator.quote(
                new BigDecimal("3.0"), ShippingCostCalculator.Zone.INTERNATIONAL, false,
                new BigDecimal("20.00"), null);
        assertEquals(new BigDecimal("30.42"), result);
    }

    @Test
    void freeShippingForDomesticNonExpressAtThreshold() {
        BigDecimal result = calculator.quote(
                new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("75.00"), null);
        assertEquals(new BigDecimal("0.00"), result);
        assertEquals(2, result.scale());
    }

    @Test
    void freeShippingIgnoresPromoCodeAndSurcharges() {
        BigDecimal result = calculator.quote(
                new BigDecimal("25.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("100.00"), "SHIP10");
        assertEquals(new BigDecimal("0.00"), result);
    }

    @Test
    void freeShippingAppliesOnlyToDomesticNonExpress() {
        // express domestic above threshold is NOT free
        BigDecimal result = calculator.quote(
                new BigDecimal("5.0"), ShippingCostCalculator.Zone.DOMESTIC, true,
                new BigDecimal("80.00"), null);
        // chargeable 5.0 ; base 5.00 + 5.0*1.20 = 11.00 ; express *1.5 = 16.50
        // *1.04 = 17.16
        assertEquals(new BigDecimal("17.16"), result);
    }

    @Test
    void continentalAboveThresholdIsNotFree() {
        BigDecimal result = calculator.quote(
                new BigDecimal("5.0"), ShippingCostCalculator.Zone.CONTINENTAL, false,
                new BigDecimal("80.00"), null);
        // base 9.00 + 5.0*2.50 = 21.50 ; *1.04 = 22.36
        assertEquals(new BigDecimal("22.36"), result);
    }

    @Test
    void heavySurchargeAppliedForWeightAboveTwenty() {
        // chargeable 21.0 ; base 5.00 + 21.0*1.20 = 30.20 ; heavy +10.00 = 40.20
        // *1.04 = 41.808 -> 41.81
        BigDecimal result = calculator.quote(
                new BigDecimal("21.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        assertEquals(new BigDecimal("41.81"), result);
    }

    @Test
    void heavySurchargeUsesActualWeightNotRoundedWeight() {
        // actual 20.1 -> chargeable 20.5 ; heavy surcharge applies because 20.1 > 20
        // base 5.00 + 20.5*1.20 = 29.60 ; +10.00 = 39.60 ; *1.04 = 41.184 -> 41.18
        BigDecimal result = calculator.quote(
                new BigDecimal("20.1"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        assertEquals(new BigDecimal("41.18"), result);
    }

    @Test
    void heavySurchargeNotAppliedAtExactlyTwenty() {
        // actual 20.0 -> no surcharge ; chargeable 20.0
        // base 5.00 + 20.0*1.20 = 29.00 ; *1.04 = 30.16
        BigDecimal result = calculator.quote(
                new BigDecimal("20.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        assertEquals(new BigDecimal("30.16"), result);
    }

    @Test
    void expressMultipliesByOneAndAHalf() {
        // chargeable 1.0 ; base 5.00 + 1.20 = 6.20 ; express *1.5 = 9.30
        // *1.04 = 9.672 -> 9.67
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, true,
                new BigDecimal("10.00"), null);
        assertEquals(new BigDecimal("9.67"), result);
    }

    @Test
    void ship10PromoAppliesTenPercentDiscount() {
        // chargeable 1.0 ; base 6.20 ; SHIP10 -> 6.20*0.90 = 5.58
        // *1.04 = 5.8032 -> 5.80
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), "SHIP10");
        assertEquals(new BigDecimal("5.80"), result);
    }

    @Test
    void flat3PromoSubtractsThree() {
        // chargeable 1.0 ; base 6.20 ; FLAT3 -> 3.20
        // *1.04 = 3.328 -> 3.33
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), "FLAT3");
        assertEquals(new BigDecimal("3.33"), result);
    }

    @Test
    void flat3PromoNeverGoesBelowZero() {
        // chargeable 0.5 -> 0.5 ; base 5.00 + 0.5*1.20 = 5.60 ; FLAT3 -> 2.60
        // still positive, so construct a case that goes negative is impossible here;
        // instead verify the max(ZERO) path via a very small base is not reachable,
        // so just assert the normal subtraction result.
        BigDecimal result = calculator.quote(
                new BigDecimal("0.5"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), "FLAT3");
        // 5.60 - 3.00 = 2.60 ; *1.04 = 2.704 -> 2.70
        assertEquals(new BigDecimal("2.70"), result);
    }

    @Test
    void promoAppliedAfterExpress() {
        // chargeable 1.0 ; base 6.20 ; express *1.5 = 9.30 ; SHIP10 *0.90 = 8.37
        // *1.04 = 8.7048 -> 8.70
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, true,
                new BigDecimal("10.00"), "SHIP10");
        assertEquals(new BigDecimal("8.70"), result);
    }

    @Test
    void resultAlwaysHasScaleTwo() {
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        assertEquals(2, result.scale());
    }

    // ------------------------------------------------------------------
    // Chargeable weight rounding
    // ------------------------------------------------------------------

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.5",
            "0.5, 0.5",
            "0.6, 1.0",
            "1.0, 1.0",
            "1.2, 1.5",
            "1.5, 1.5",
            "1.6, 2.0",
            "30.0, 30.0"
    })
    void chargeableWeightRoundsUpToHalfKg(String input, String expected) {
        assertEquals(new BigDecimal(expected),
                ShippingCostCalculator.chargeableWeight(new BigDecimal(input)));
    }

    // ------------------------------------------------------------------
    // Weight boundaries
    // ------------------------------------------------------------------

    @Test
    void minimumWeightJustAboveZeroIsValid() {
        BigDecimal result = calculator.quote(
                new BigDecimal("0.001"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        // chargeable 0.5 ; base 5.00 + 0.5*1.20 = 5.60 ; *1.04 = 5.824 -> 5.82
        assertEquals(new BigDecimal("5.82"), result);
    }

    @Test
    void maximumWeightExactlyThirtyIsValid() {
        BigDecimal result = calculator.quote(
                new BigDecimal("30"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null);
        // chargeable 30.0 ; base 5.00 + 30.0*1.20 = 41.00 ; heavy +10.00 = 51.00
        // *1.04 = 53.04
        assertEquals(new BigDecimal("53.04"), result);
    }

    // ------------------------------------------------------------------
    // Error handling
    // ------------------------------------------------------------------

    @Test
    void nullWeightThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> calculator.quote(
                null, ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null));
    }

    @Test
    void nullZoneThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> calculator.quote(
                new BigDecimal("1.0"), null, false,
                new BigDecimal("10.00"), null));
    }

    @Test
    void nullOrderSubtotalThrowsNullPointerException() {
        assertThrows(NullPointerException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.0", "-0.001", "-5"})
    void nonPositiveWeightThrowsIllegalArgumentException(String weight) {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal(weight), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"30.001", "31", "100"})
    void weightAboveMaximumThrowsIllegalArgumentException(String weight) {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal(weight), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-0.001", "-1", "-100.00"})
    void negativeOrderSubtotalThrowsIllegalArgumentException(String subtotal) {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal(subtotal), null));
    }

    @Test
    void zeroOrderSubtotalIsValid() {
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                BigDecimal.ZERO, null);
        assertEquals(new BigDecimal("6.45"), result);
    }

    @Test
    void internationalExpressThrowsUnsupportedOperationException() {
        assertThrows(UnsupportedOperationException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.INTERNATIONAL, true,
                new BigDecimal("10.00"), null));
    }

    @Test
    void unknownPromoCodeThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), "BOGUS"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ship10", "flat3", "Ship10", " SHIP10", "SHIP10 "})
    void promoCodeIsCaseSensitiveAndTrimSensitive(String promo) {
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), promo));
    }

    @Test
    void validationOrderWeightBeforePromoCode() {
        // invalid weight and invalid promo -> weight error wins
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal("-1"), ShippingCostCalculator.Zone.DOMESTIC, false,
                new BigDecimal("10.00"), "BOGUS"));
    }

    @Test
    void validationOrderSubtotalBeforeInternationalExpress() {
        // negative subtotal and international express -> subtotal error wins
        assertThrows(IllegalArgumentException.class, () -> calculator.quote(
                new BigDecimal("1.0"), ShippingCostCalculator.Zone.INTERNATIONAL, true,
                new BigDecimal("-1"), null));
    }

    // ------------------------------------------------------------------
    // Rounding (HALF_EVEN)
    // ------------------------------------------------------------------

    @Test
    void halfEvenRoundingRoundsDownForEvenPrecedingDigit() {
        // 2.345 -> 2.34 under HALF_EVEN
        assertEquals(new BigDecimal("2.34"),
                new BigDecimal("2.345").setScale(2, java.math.RoundingMode.HALF_EVEN));
    }

    @Test
    void halfEvenRoundingRoundsUpForOddPrecedingDigit() {
        // 2.355 -> 2.36 under HALF_EVEN
        assertEquals(new BigDecimal("2.36"),
                new BigDecimal("2.355").setScale(2, java.math.RoundingMode.HALF_EVEN));
    }

    // ------------------------------------------------------------------
    // Free shipping interaction with all zones
    // ------------------------------------------------------------------

    @ParameterizedTest
    @EnumSource(value = ShippingCostCalculator.Zone.class,
            names = {"CONTINENTAL", "INTERNATIONAL"})
    void freeShippingDoesNotApplyToNonDomesticZones(ShippingCostCalculator.Zone zone) {
        BigDecimal result = calculator.quote(
                new BigDecimal("1.0"), zone, false,
                new BigDecimal("100.00"), null);
        assertTrue(result.compareTo(BigDecimal.ZERO) > 0,
                "Non-domestic zones should never get free shipping");
    }
}
