package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import org.junit.jupiter.api.BeforeEach;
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

    // ---------- chargeableWeight ----------

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.5",
            "0.5, 0.5",
            "1.0, 1.0",
            "1.2, 1.5",
            "1.5, 1.5",
            "2.0, 2.0",
            "2.01, 2.5",
            "20.1, 20.5",
            "30, 30"
    })
    void chargeableWeightRoundsUpToHalfKg(String actual, String expected) {
        BigDecimal result = ShippingCostCalculator.chargeableWeight(bd(actual));
        assertEquals(0, bd(expected).compareTo(result), "chargeable weight of " + actual + " was " + result);
    }

    // ---------- normal base costs ----------

    @Test
    void domesticBasicCost() {
        // 5.00 + 1.0*1.20 = 6.20; *1.04 = 6.448 -> 6.45
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void continentalBasicCost() {
        // 9.00 + 2.0*2.50 = 14.00; *1.04 = 14.56
        assertEquals(bd("14.56"), quote("2.0", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void internationalBasicCost() {
        // 15.00 + 1.0*4.75 = 19.75; *1.04 = 20.54
        assertEquals(bd("20.54"), quote("1.0", Zone.INTERNATIONAL, false, "10.00", null));
    }

    @Test
    void weightIsRoundedUpBeforePricing() {
        // 1.2 -> 1.5 kg: 5.00 + 1.5*1.20 = 6.80; *1.04 = 7.072 -> 7.07
        assertEquals(bd("7.07"), quote("1.2", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void tinyWeightIsChargedAsHalfKg() {
        // 0.1 -> 0.5 kg: 5.00 + 0.6 = 5.60; *1.04 = 5.824 -> 5.82
        assertEquals(bd("5.82"), quote("0.1", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void resultAlwaysHasScaleTwo() {
        assertEquals(2, quote("1.0", Zone.DOMESTIC, false, "0", null).scale());
        assertEquals(2, quote("2.0", Zone.CONTINENTAL, true, "0", "SHIP10").scale());
        assertEquals(2, quote("1", Zone.INTERNATIONAL, false, "0", "FLAT3").scale());
        assertEquals(2, quote("1", Zone.DOMESTIC, false, "100", null).scale());
    }

    // ---------- heavy surcharge ----------

    @Test
    void noHeavySurchargeAtExactlyTwentyKg() {
        // 5.00 + 20*1.20 = 29.00; *1.04 = 30.16
        assertEquals(bd("30.16"), quote("20", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void heavySurchargeJustAboveTwentyKg() {
        // chargeable 20.5: 5.00 + 24.60 = 29.60; +10 = 39.60; *1.04 = 41.184 -> 41.18
        assertEquals(bd("41.18"), quote("20.1", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void heavySurchargeUsesActualWeightNotChargeable() {
        // actual 20.5 > 20 -> surcharge; same as above
        assertEquals(bd("41.18"), quote("20.5", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void maximumWeightIsAccepted() {
        // 5.00 + 30*1.20 = 41.00; +10 = 51.00; *1.04 = 53.04
        assertEquals(bd("53.04"), quote("30", Zone.DOMESTIC, false, "0", null));
    }

    // ---------- express ----------

    @Test
    void expressDomestic() {
        // 6.20 * 1.5 = 9.30; *1.04 = 9.672 -> 9.67
        assertEquals(bd("9.67"), quote("1.0", Zone.DOMESTIC, true, "10.00", null));
    }

    @Test
    void expressContinental() {
        // 14.00 * 1.5 = 21.00; *1.04 = 21.84
        assertEquals(bd("21.84"), quote("2.0", Zone.CONTINENTAL, true, "10.00", null));
    }

    // ---------- promo codes ----------

    @Test
    void ship10GivesTenPercentOff() {
        // 6.20 * 0.90 = 5.58; *1.04 = 5.8032 -> 5.80
        assertEquals(bd("5.80"), quote("1.0", Zone.DOMESTIC, false, "10.00", "SHIP10"));
    }

    @Test
    void flat3GivesThreeOff() {
        // 6.20 - 3.00 = 3.20; *1.04 = 3.328 -> 3.33
        assertEquals(bd("3.33"), quote("1.0", Zone.DOMESTIC, false, "10.00", "FLAT3"));
    }

    @Test
    void promoIsAppliedAfterExpress() {
        // 21.00 * 0.90 = 18.90; *1.04 = 19.656 -> 19.66
        assertEquals(bd("19.66"), quote("2.0", Zone.CONTINENTAL, true, "10.00", "SHIP10"));
        // 21.00 - 3.00 = 18.00; *1.04 = 18.72
        assertEquals(bd("18.72"), quote("2.0", Zone.CONTINENTAL, true, "10.00", "FLAT3"));
    }

    @Test
    void promoIsAppliedAfterHeavySurcharge() {
        // 39.60 * 0.90 = 35.64; *1.04 = 37.0656 -> 37.07
        assertEquals(bd("37.07"), quote("20.1", Zone.DOMESTIC, false, "0", "SHIP10"));
    }

    @Test
    void nullPromoMeansNoCode() {
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "0", null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ship10", "Ship10", "flat3", "BOGUS", "", " SHIP10", "SHIP10 "})
    void unknownOrWrongCasePromoThrows(String code) {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", Zone.DOMESTIC, false, "10.00", code));
    }

    // ---------- free shipping ----------

    @Test
    void freeShippingAtThreshold() {
        BigDecimal result = quote("1.0", Zone.DOMESTIC, false, "75.00", null);
        assertEquals(bd("0.00"), result);
        assertEquals(2, result.scale());
    }

    @Test
    void freeShippingAboveThresholdEvenForHeavyParcel() {
        assertEquals(bd("0.00"), quote("30", Zone.DOMESTIC, false, "100.00", null));
    }

    @Test
    void noFreeShippingJustBelowThreshold() {
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "74.99", null));
    }

    @Test
    void freeShippingIgnoresValidPromoCode() {
        assertEquals(bd("0.00"), quote("1.0", Zone.DOMESTIC, false, "80.00", "SHIP10"));
        assertEquals(bd("0.00"), quote("1.0", Zone.DOMESTIC, false, "80.00", "FLAT3"));
    }

    @Test
    void noFreeShippingForExpressDomestic() {
        assertEquals(bd("9.67"), quote("1.0", Zone.DOMESTIC, true, "100.00", null));
    }

    @Test
    void noFreeShippingForContinental() {
        // 9.00 + 2.50 = 11.50; *1.04 = 11.96
        assertEquals(bd("11.96"), quote("1.0", Zone.CONTINENTAL, false, "100.00", null));
    }

    @Test
    void noFreeShippingForInternational() {
        assertEquals(bd("20.54"), quote("1.0", Zone.INTERNATIONAL, false, "100.00", null));
    }

    // ---------- validation ----------

    @Test
    void zeroWeightIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", Zone.DOMESTIC, false, "10", null));
    }

    @Test
    void negativeWeightIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("-1", Zone.DOMESTIC, false, "10", null));
    }

    @Test
    void weightAboveMaximumIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("30.01", Zone.DOMESTIC, false, "10", null));
    }

    @Test
    void smallestPositiveWeightIsAccepted() {
        assertDoesNotThrow(() -> quote("0.001", Zone.DOMESTIC, false, "10", null));
    }

    @Test
    void negativeSubtotalIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", Zone.DOMESTIC, false, "-0.01", null));
    }

    @Test
    void zeroSubtotalIsAccepted() {
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "0", null));
    }

    @Test
    void internationalExpressIsUnsupported() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", Zone.INTERNATIONAL, true, "10", null));
    }

    @Test
    void invalidWeightIsReportedBeforeInternationalExpress() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", Zone.INTERNATIONAL, true, "10", null));
    }

    @Test
    void internationalExpressIsReportedBeforeUnknownPromo() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1.0", Zone.INTERNATIONAL, true, "10", "BOGUS"));
    }

    @Test
    void unknownPromoIsRejectedEvenWhenShippingWouldBeFree() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1.0", Zone.DOMESTIC, false, "100.00", "BOGUS"));
    }

    // ---------- null arguments ----------

    @Test
    void nullWeightThrowsNpe() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(null, Zone.DOMESTIC, false, bd("10"), null));
    }

    @Test
    void nullZoneThrowsNpe() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1.0"), null, false, bd("10"), null));
    }

    @Test
    void nullSubtotalThrowsNpe() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1.0"), Zone.DOMESTIC, false, null, null));
    }
}
