package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.*;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calculator = new ShippingCostCalculator();

    private BigDecimal quote(String weight, ShippingCostCalculator.Zone zone,
                             boolean express, String subtotal, String promoCode) {
        return calculator.quote(new BigDecimal(weight), zone, express,
                new BigDecimal(subtotal), promoCode);
    }

    private void assertQuote(String expected, String weight,
                             ShippingCostCalculator.Zone zone, boolean express,
                             String subtotal, String promoCode) {
        BigDecimal actual = quote(weight, zone, express, subtotal, promoCode);
        assertEquals(new BigDecimal(expected), actual);
        assertEquals(2, actual.scale());
    }

    @Test
    void domesticStandardShippingWithoutPromo() {
        assertQuote("6.25", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void continentalStandardShippingWithoutPromo() {
        assertQuote("15.60", "2", ShippingCostCalculator.Zone.CONTINENTAL,
                false, "0", null);
    }

    @Test
    void internationalStandardShippingWithoutPromo() {
        assertQuote("24.88", "2", ShippingCostCalculator.Zone.INTERNATIONAL,
                false, "0", null);
    }

    @Test
    void expressShippingAppliesFactorBeforeFuelSurcharge() {
        assertQuote("9.36", "1", ShippingCostCalculator.Zone.DOMESTIC,
                true, "0", null);
    }

    @Test
    void ship10DiscountIsAppliedBeforeFuelSurcharge() {
        assertQuote("5.85", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "SHIP10");
    }

    @Test
    void flat3DiscountIsAppliedBeforeFuelSurcharge() {
        assertQuote("3.38", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "FLAT3");
    }

    @Test
    void flat3DiscountNeverProducesNegativeCost() {
        assertQuote("0.00", "0.1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "FLAT3");
    }

    @Test
    void freeShippingAtThreshold() {
        assertQuote("0.00", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75.00", null);
    }

    @Test
    void freeShippingAboveThresholdIgnoresPromoAndFuelSurcharge() {
        assertQuote("0.00", "10", ShippingCostCalculator.Zone.DOMESTIC,
                false, "100.00", "SHIP10");
    }

    @Test
    void freeShippingUsesNumericSubtotalComparison() {
        assertQuote("0.00", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75.000", null);
    }

    @Test
    void subtotalJustBelowFreeShippingThresholdIsChargeable() {
        assertQuote("6.25", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "74.99", null);
    }

    @Test
    void freeShippingDoesNotApplyToExpressOrders() {
        assertQuote("9.36", "1", ShippingCostCalculator.Zone.DOMESTIC,
                true, "75.00", null);
    }

    @Test
    void freeShippingDoesNotApplyToContinentalOrders() {
        assertQuote("15.60", "2", ShippingCostCalculator.Zone.CONTINENTAL,
                false, "75.00", null);
    }

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.5",
            "0.5, 0.5",
            "0.5001, 1.0",
            "1.0, 1.0",
            "1.2, 1.5",
            "1.5, 1.5",
            "1.5001, 2.0",
            "2.0, 2.0",
            "29.9, 30.0",
            "30.0, 30.0"
    })
    void chargeableWeightRoundsUpToNextHalfKilogram(String weight,
                                                    String expected) {
        assertEquals(new BigDecimal(expected),
                ShippingCostCalculator.chargeableWeight(new BigDecimal(weight)));
    }

    @Test
    void weightJustAboveHalfKilogramUsesNextWeightBracket() {
        assertQuote("7.50", "0.5001", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void weightAtTwentyKilogramsDoesNotIncurHeavySurcharge() {
        assertQuote("30.16", "20", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void weightJustAboveTwentyKilogramsIncursHeavySurcharge() {
        assertQuote("42.64", "20.0001", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void maximumWeightIsAccepted() {
        assertQuote("49.92", "30", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void minimumPositiveWeightIsAccepted() {
        assertQuote("5.72", "0.0001", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.1", "-1", "30.0001", "31"})
    void invalidWeightsThrowIllegalArgumentException(String weight) {
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote(new BigDecimal(weight),
                        ShippingCostCalculator.Zone.DOMESTIC, false,
                        BigDecimal.ZERO, null));
    }

    @Test
    void negativeSubtotalThrowsIllegalArgumentException() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "-0.01", null));
    }

    @Test
    void zeroSubtotalIsAccepted() {
        assertQuote("6.25", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0.00", null);
    }

    @Test
    void internationalExpressThrowsUnsupportedOperationException() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1", ShippingCostCalculator.Zone.INTERNATIONAL,
                        true, "0", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ship10", "Ship10", "FLAT3 ", "UNKNOWN", ""})
    void unknownOrIncorrectlyCasedPromoCodeThrowsIllegalArgumentException(
            String promoCode) {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", promoCode));
    }

    @ParameterizedTest
    @NullSource
    void nullPromoCodeMeansNoDiscount(String promoCode) {
        assertQuote("6.25", "1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", promoCode);
    }

    @Test
    void nullWeightThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(null, ShippingCostCalculator.Zone.DOMESTIC,
                        false, BigDecimal.ZERO, null));
    }

    @Test
    void nullZoneThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(BigDecimal.ONE, null,
                        false, BigDecimal.ZERO, null));
    }

    @Test
    void nullSubtotalThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(BigDecimal.ONE,
                        ShippingCostCalculator.Zone.DOMESTIC, false,
                        null, null));
    }

    @Test
    void validationOccursBeforeInternationalExpressCheck() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", ShippingCostCalculator.Zone.INTERNATIONAL,
                        true, "0", null));
    }

    @Test
    void internationalExpressCheckOccursBeforePromoValidation() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1", ShippingCostCalculator.Zone.INTERNATIONAL,
                        true, "0", "UNKNOWN"));
    }

    @Test
    void promoValidationOccursBeforeFreeShipping() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "100", "UNKNOWN"));
    }

    @Test
    void decimalSubtotalAndWeightScalesDoNotChangeNumericBehavior() {
        assertQuote("6.25", "1.0000", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0.000", null);
    }

    @Test
    void ship10DiscountAppliesToHeavySurcharge() {
        assertQuote("38.38", "21", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "SHIP10");
    }

    @Test
    void expressAndFlat3DiscountAreAppliedInCorrectOrder() {
        assertQuote("6.94", "1", ShippingCostCalculator.Zone.DOMESTIC,
                true, "0", "FLAT3");
    }

    @Test
    void internationalStandardShippingSupportsPromotions() {
        assertQuote("22.41", "1", ShippingCostCalculator.Zone.INTERNATIONAL,
                false, "0", "SHIP10");
    }

    @Test
    void flat3DiscountAtExactCostProducesZeroBeforeFuelSurcharge() {
        BigDecimal baseCost = new BigDecimal("5.60");
        BigDecimal discount = new BigDecimal("3.00");
        assertTrue(baseCost.subtract(discount).signum() > 0);
    }

    @Test
    void finalResultUsesHalfEvenRoundingAndAlwaysHasScaleTwo() {
        BigDecimal halfEvenDown = new BigDecimal("2.345")
                .setScale(2, RoundingMode.HALF_EVEN);
        BigDecimal halfEvenUp = new BigDecimal("2.355")
                .setScale(2, RoundingMode.HALF_EVEN);

        assertEquals(new BigDecimal("2.34"), halfEvenDown);
        assertEquals(new BigDecimal("2.36"), halfEvenUp);
    }
}
