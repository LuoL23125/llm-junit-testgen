package edu.neu.testgen;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calculator = new ShippingCostCalculator();

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    private BigDecimal quote(String weight, ShippingCostCalculator.Zone zone,
                             boolean express, String subtotal, String promo) {
        return calculator.quote(bd(weight), zone, express, bd(subtotal), promo);
    }

    private void assertQuote(String expected, String weight,
                             ShippingCostCalculator.Zone zone, boolean express,
                             String subtotal, String promo) {
        BigDecimal actual = quote(weight, zone, express, subtotal, promo);
        assertEquals(bd(expected), actual);
        assertEquals(2, actual.scale());
    }

    @Test
    void domesticMinimumChargeableWeight() {
        assertQuote("5.62", "0.1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @ParameterizedTest
    @MethodSource("chargeableWeightCases")
    void chargeableWeightRoundsUpCorrectly(String weight, String expected) {
        assertEquals(bd(expected),
                ShippingCostCalculator.chargeableWeight(bd(weight)));
    }

    static Stream<Arguments> chargeableWeightCases() {
        return Stream.of(
                Arguments.of("0.1", "0.5"),
                Arguments.of("0.5", "0.5"),
                Arguments.of("0.5001", "1.0"),
                Arguments.of("1.2", "1.5"),
                Arguments.of("1.5", "1.5"),
                Arguments.of("1.5001", "2.0"),
                Arguments.of("2.0", "2.0"),
                Arguments.of("29.9", "30.0"),
                Arguments.of("30", "30.0")
        );
    }

    @ParameterizedTest
    @MethodSource("zoneBaseCostCases")
    void calculatesBaseCostForEachZone(String expected, String weight,
                                        ShippingCostCalculator.Zone zone) {
        assertQuote(expected, weight, zone, false, "0", null);
    }

    static Stream<Arguments> zoneBaseCostCases() {
        return Stream.of(
                Arguments.of("5.62", "0.1", ShippingCostCalculator.Zone.DOMESTIC),
                Arguments.of("6.80", "1.0", ShippingCostCalculator.Zone.DOMESTIC),
                Arguments.of("6.80", "1.0", ShippingCostCalculator.Zone.DOMESTIC),
                Arguments.of("11.70", "1.0", ShippingCostCalculator.Zone.CONTINENTAL),
                Arguments.of("22.02", "1.0", ShippingCostCalculator.Zone.INTERNATIONAL)
        );
    }

    @Test
    void domesticFreeShippingAtThreshold() {
        assertQuote("0.00", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75.00", null);
    }

    @Test
    void domesticFreeShippingAboveThreshold() {
        assertQuote("0.00", "30", ShippingCostCalculator.Zone.DOMESTIC,
                false, "100.00", "SHIP10");
    }

    @Test
    void domesticFreeShippingIgnoresFuelAndPromoDiscounts() {
        assertQuote("0.00", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75.01", "FLAT3");
    }

    @Test
    void domesticShippingBelowFreeThresholdIsCharged() {
        assertQuote("6.80", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "74.99", null);
    }

    @Test
    void expressShippingDoesNotQualifyForFreeShipping() {
        assertQuote("10.61", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                true, "100.00", null);
    }

    @Test
    void otherZonesDoNotQualifyForFreeShipping() {
        assertQuote("11.70", "1.0", ShippingCostCalculator.Zone.CONTINENTAL,
                false, "100.00", null);
        assertQuote("22.02", "1.0", ShippingCostCalculator.Zone.INTERNATIONAL,
                false, "100.00", null);
    }

    @Test
    void heavySurchargeAppliesAboveTwentyKilograms() {
        assertQuote("37.44", "20.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
        assertQuote("48.88", "20.01", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void maximumWeightIsAccepted() {
        assertQuote("41.44", "30", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void expressMultipliesCostBeforeFuelSurcharge() {
        assertQuote("10.61", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                true, "0", null);
    }

    @Test
    void ship10DiscountAppliesBeforeFuelSurcharge() {
        assertQuote("6.36", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "SHIP10");
    }

    @Test
    void flat3DiscountAppliesBeforeFuelSurcharge() {
        assertQuote("3.95", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "FLAT3");
    }

    @Test
    void flat3DiscountNeverProducesNegativeCost() {
        assertQuote("0.00", "0.1", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "FLAT3");
    }

    @Test
    void promoCodesAreCaseSensitive() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", "ship10"));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", "flat3"));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", ""));
    }

    @Test
    void nullPromoCodeMeansNoDiscount() {
        assertQuote("6.80", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void internationalExpressIsUnsupported() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.INTERNATIONAL,
                        true, "0", null));
    }

    @Test
    void invalidWeightValuesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", null));
        assertThrows(IllegalArgumentException.class,
                () -> quote("-0.1", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", null));
        assertThrows(IllegalArgumentException.class,
                () -> quote("30.01", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "0", null));
    }

    @Test
    void invalidSubtotalIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "-0.01", null));
    }

    @Test
    void nullWeightIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(null, ShippingCostCalculator.Zone.DOMESTIC,
                        false, bd("0"), null));
    }

    @Test
    void nullZoneIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(bd("1.0"), null,
                        false, bd("0"), null));
    }

    @Test
    void nullSubtotalIsRejected() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(bd("1.0"),
                        ShippingCostCalculator.Zone.DOMESTIC,
                        false, null, null));
    }

    @Test
    void validationOccursBeforeFreeShipping() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "100", null));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "-1", null));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "100", "INVALID"));
    }

    @Test
    void internationalExpressValidationPrecedesPromoValidation() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.INTERNATIONAL,
                        true, "0", "INVALID"));
    }

    @Test
    void promoValidationOccursBeforeFreeShipping() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", ShippingCostCalculator.Zone.DOMESTIC,
                        false, "75", "UNKNOWN"));
    }

    @Test
    void zeroSubtotalIsValid() {
        assertQuote("6.80", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void decimalSubtotalComparisonIgnoresScale() {
        assertQuote("0.00", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75", null);
        assertQuote("0.00", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                false, "75.000", null);
    }

    @Test
    void heavySurchargeUsesActualWeightRatherThanRoundedWeight() {
        assertQuote("31.20", "19.999", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
        assertQuote("48.88", "20.001", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", null);
    }

    @Test
    void internationalNonExpressShippingIsSupported() {
        assertQuote("22.02", "1.0", ShippingCostCalculator.Zone.INTERNATIONAL,
                false, "0", null);
    }

    @Test
    void combinedExpressAndShip10DiscountsApplyInCorrectOrder() {
        assertQuote("9.55", "1.0", ShippingCostCalculator.Zone.DOMESTIC,
                true, "0", "SHIP10");
    }

    @Test
    void combinedHeavySurchargeAndFlatDiscountAreApplied() {
        assertQuote("47.76", "20.01", ShippingCostCalculator.Zone.DOMESTIC,
                false, "0", "FLAT3");
    }

    @Test
    void resultsAlwaysHaveScaleTwo() {
        for (ShippingCostCalculator.Zone zone : ShippingCostCalculator.Zone.values()) {
            BigDecimal result = calculator.quote(
                    bd("2.1"), zone, false, bd("0"), null);
            assertEquals(2, result.scale());
        }
    }
}
