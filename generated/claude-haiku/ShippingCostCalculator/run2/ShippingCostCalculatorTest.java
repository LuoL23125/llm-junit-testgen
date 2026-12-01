package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calc = new ShippingCostCalculator();

    private static BigDecimal d(String s) {
        return new BigDecimal(s);
    }

    private BigDecimal quote(String weight, ShippingCostCalculator.Zone zone, boolean express,
                             String subtotal, String promo) {
        return calc.quote(d(weight), zone, express, d(subtotal), promo);
    }

    // ---------- Normal behavior ----------

    @Test
    void domesticStandardOneKgUnderThreshold() {
        assertEquals(d("6.45"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "20.00", null));
    }

    @Test
    void nullPromoCodeMeansNoCode() {
        assertEquals(d("6.45"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "20.00", null));
    }

    @ParameterizedTest
    @CsvSource({
            "1.0, DOMESTIC, 6.45",
            "1.0, CONTINENTAL, 11.96",
            "1.0, INTERNATIONAL, 20.54"
    })
    void zoneBaseFeeAndRateApplied(String weight, ShippingCostCalculator.Zone zone, String expected) {
        assertEquals(d(expected), quote(weight, zone, false, "0.00", null));
    }

    @ParameterizedTest
    @CsvSource({
            "0.01, 5.82",
            "0.1, 5.82",
            "0.5, 5.82",
            "0.6, 6.45",
            "1.2, 7.07",
            "1.5, 7.07",
            "1.6, 7.70"
    })
    void weightIsRoundedUpToNextHalfKg(String weight, String expected) {
        assertEquals(d(expected), quote(weight, ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", null));
    }

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.5",
            "0.5, 0.5",
            "0.6, 1.0",
            "1.2, 1.5",
            "1.5, 1.5",
            "30, 30"
    })
    void chargeableWeightRoundsUpToHalfKgMultiple(String input, String expected) {
        assertEquals(0, d(expected).compareTo(ShippingCostCalculator.chargeableWeight(d(input))));
    }

    @Test
    void resultAlwaysHasScaleTwo() {
        assertEquals(2, quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "20.00", null).scale());
        assertEquals(2, quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "80.00", null).scale());
    }

    // ---------- Free shipping ----------

    @Test
    void domesticNonExpressAtThresholdIsFree() {
        assertEquals(d("0.00"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "75.00", null));
    }

    @Test
    void domesticNonExpressAboveThresholdIsFree() {
        assertEquals(d("0.00"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "100.00", null));
    }

    @Test
    void justBelowFreeShippingThresholdIsCharged() {
        assertEquals(d("6.45"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "74.99", null));
    }

    @Test
    void freeShippingDoesNotApplyToDomesticExpress() {
        assertEquals(d("9.67"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "100.00", null));
    }

    @Test
    void freeShippingDoesNotApplyToContinental() {
        assertEquals(d("11.96"), quote("1.0", ShippingCostCalculator.Zone.CONTINENTAL, false, "100.00", null));
    }

    @Test
    void freeShippingIgnoresPromoCode() {
        assertEquals(d("0.00"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "80.00", "FLAT3"));
    }

    // ---------- Heavy surcharge ----------

    @Test
    void weightExactlyTwentyKgIsNotHeavy() {
        assertEquals(d("61.36"), quote("20", ShippingCostCalculator.Zone.CONTINENTAL, false, "0.00", null));
    }

    @Test
    void weightAboveTwentyKgGetsHeavySurcharge() {
        assertEquals(d("73.06"), quote("20.1", ShippingCostCalculator.Zone.CONTINENTAL, false, "0.00", null));
    }

    @Test
    void maximumWeightIsAccepted() {
        assertEquals(d("97.76"), quote("30", ShippingCostCalculator.Zone.CONTINENTAL, false, "0.00", null));
    }

    // ---------- Express ----------

    @Test
    void domesticExpressMultipliesByOnePointFive() {
        assertEquals(d("9.67"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "0.00", null));
    }

    @Test
    void expressIsAppliedAfterHeavySurcharge() {
        assertEquals(d("109.59"), quote("20.1", ShippingCostCalculator.Zone.CONTINENTAL, true, "0.00", null));
    }

    @Test
    void internationalExpressIsRejected() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.INTERNATIONAL, true, "0.00", null));
    }

    @Test
    void internationalExpressIsRejectedBeforePromoValidation() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.INTERNATIONAL, true, "0.00", "bogus"));
    }

    @Test
    void internationalStandardCost() {
        assertEquals(d("25.48"), quote("2.0", ShippingCostCalculator.Zone.INTERNATIONAL, false, "0.00", null));
    }

    // ---------- Promo codes ----------

    @Test
    void ship10GivesTenPercentOff() {
        assertEquals(d("5.80"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", "SHIP10"));
    }

    @Test
    void ship10OnContinental() {
        assertEquals(d("10.76"), quote("1.0", ShippingCostCalculator.Zone.CONTINENTAL, false, "0.00", "SHIP10"));
    }

    @Test
    void flat3TakesThreeOff() {
        assertEquals(d("3.33"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", "FLAT3"));
    }

    @Test
    void flat3OnMinimumDomesticCost() {
        assertEquals(d("2.70"), quote("0.1", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", "FLAT3"));
    }

    @Test
    void ship10AppliedAfterExpress() {
        assertEquals(d("8.70"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "0.00", "SHIP10"));
    }

    @Test
    void flat3AppliedAfterExpress() {
        assertEquals(d("6.55"), quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "0.00", "FLAT3"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ship10", "Flat3", " SHIP10", "SAVE50", ""})
    void unknownOrMiscasedPromoCodesAreRejected(String promo) {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", promo));
    }

    // ---------- Validation and error handling ----------

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "-0.01", "30.01", "100"})
    void weightOutsideZeroExclusiveToThirtyInclusiveIsRejected(String weight) {
        assertThrows(IllegalArgumentException.class,
                () -> quote(weight, ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", null));
    }

    @Test
    void negativeSubtotalIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "-0.01", null));
    }

    @Test
    void nullWeightIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(null, ShippingCostCalculator.Zone.DOMESTIC, false, d("0.00"), null));
    }

    @Test
    void nullZoneIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(d("1.0"), null, false, d("0.00"), null));
    }

    @Test
    void nullSubtotalIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(d("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false, null, null));
    }
}
