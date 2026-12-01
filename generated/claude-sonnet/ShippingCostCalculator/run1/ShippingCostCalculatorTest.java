package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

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

    // ---------- Normal behavior: base cost ----------

    @Test
    void domesticExactHalfMultipleWeight() {
        // 5.00 + 1.0*1.20 = 6.20; *1.04 = 6.448 -> 6.45
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void domesticWeightRoundsUpToNextHalfKg() {
        // 1.2 -> 1.5; 5.00 + 1.80 = 6.80; *1.04 = 7.072 -> 7.07
        assertEquals(bd("7.07"), quote("1.2", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void domesticTinyWeightChargedAsHalfKg() {
        // 0.1 -> 0.5; 5.00 + 0.60 = 5.60; *1.04 = 5.824 -> 5.82
        assertEquals(bd("5.82"), quote("0.1", Zone.DOMESTIC, false, "10.00", null));
        assertEquals(bd("5.82"), quote("0.001", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void continentalCost() {
        // 9.00 + 10*2.50 = 34.00; *1.04 = 35.36
        assertEquals(bd("35.36"), quote("10", Zone.CONTINENTAL, false, "10.00", null));
        // 9.00 + 2.5*2.50 = 15.25; *1.04 = 15.86
        assertEquals(bd("15.86"), quote("2.5", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void internationalCost() {
        // 15.00 + 5*4.75 = 38.75; *1.04 = 40.30
        assertEquals(bd("40.30"), quote("5", Zone.INTERNATIONAL, false, "10.00", null));
    }

    @Test
    void resultAlwaysHasScaleTwo() {
        BigDecimal r = quote("10", Zone.CONTINENTAL, false, "0", null);
        assertEquals(2, r.scale());
        BigDecimal free = quote("1", Zone.DOMESTIC, false, "100", null);
        assertEquals(2, free.scale());
    }

    // ---------- Heavy surcharge ----------

    @Test
    void exactlyTwentyKgHasNoHeavySurcharge() {
        // 9.00 + 20*2.50 = 59.00; *1.04 = 61.36
        assertEquals(bd("61.36"), quote("20", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void justOverTwentyKgHasHeavySurchargeBasedOnActualWeight() {
        // chargeable 20.5; 9.00 + 51.25 + 10.00 = 70.25; *1.04 = 73.06
        assertEquals(bd("73.06"), quote("20.1", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void maxWeightThirtyKgIsAccepted() {
        // 9.00 + 75.00 + 10.00 = 94.00; *1.04 = 97.76
        assertEquals(bd("97.76"), quote("30", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void domesticHeavyParcel() {
        // 5.00 + 25*1.20 = 35.00 + 10.00 = 45.00; *1.04 = 46.80
        assertEquals(bd("46.80"), quote("25", Zone.DOMESTIC, false, "10.00", null));
    }

    // ---------- Express ----------

    @Test
    void expressContinental() {
        // 34.00 * 1.5 = 51.00; *1.04 = 53.04
        assertEquals(bd("53.04"), quote("10", Zone.CONTINENTAL, true, "10.00", null));
    }

    @Test
    void expressDomesticIsNeverFreeEvenAboveThreshold() {
        // 6.20 * 1.5 = 9.30; *1.04 = 9.672 -> 9.67
        assertEquals(bd("9.67"), quote("1.0", Zone.DOMESTIC, true, "100.00", null));
    }

    // ---------- Promo codes ----------

    @Test
    void ship10AppliesTenPercentOff() {
        // 34.00 * 0.90 = 30.60; *1.04 = 31.824 -> 31.82
        assertEquals(bd("31.82"), quote("10", Zone.CONTINENTAL, false, "10.00", "SHIP10"));
    }

    @Test
    void flat3SubtractsThreeBeforeFuelSurcharge() {
        // 34.00 - 3.00 = 31.00; *1.04 = 32.24
        assertEquals(bd("32.24"), quote("10", Zone.CONTINENTAL, false, "10.00", "FLAT3"));
    }

    @Test
    void flat3ReducesSmallestPossibleCost() {
        // 5.60 - 3.00 = 2.60; *1.04 = 2.704 -> 2.70
        assertEquals(bd("2.70"), quote("0.1", Zone.DOMESTIC, false, "10.00", "FLAT3"));
    }

    @Test
    void promoAppliedAfterExpress() {
        // 6.20 * 1.5 = 9.30; SHIP10 -> 8.37; *1.04 = 8.7048 -> 8.70
        assertEquals(bd("8.70"), quote("1.0", Zone.DOMESTIC, true, "10.00", "SHIP10"));
        // 9.30 - 3.00 = 6.30; *1.04 = 6.552 -> 6.55
        assertEquals(bd("6.55"), quote("1.0", Zone.DOMESTIC, true, "10.00", "FLAT3"));
    }

    // ---------- Free shipping ----------

    @Test
    void domesticNonExpressAtThresholdIsFree() {
        assertEquals(bd("0.00"), quote("1.0", Zone.DOMESTIC, false, "75.00", null));
    }

    @Test
    void domesticNonExpressAboveThresholdIsFreeEvenWhenHeavy() {
        assertEquals(bd("0.00"), quote("30", Zone.DOMESTIC, false, "500.00", null));
    }

    @Test
    void domesticJustBelowThresholdIsNotFree() {
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "74.99", null));
    }

    @Test
    void freeShippingIgnoresPromoCode() {
        assertEquals(bd("0.00"), quote("1.0", Zone.DOMESTIC, false, "100.00", "SHIP10"));
        assertEquals(bd("0.00"), quote("1.0", Zone.DOMESTIC, false, "100.00", "FLAT3"));
    }

    @Test
    void continentalAboveThresholdIsNotFree() {
        assertEquals(bd("35.36"), quote("10", Zone.CONTINENTAL, false, "100.00", null));
    }

    @Test
    void zeroSubtotalIsAllowed() {
        assertEquals(bd("6.45"), quote("1.0", Zone.DOMESTIC, false, "0", null));
    }

    // ---------- Parameterized table ----------

    @ParameterizedTest
    @CsvSource({
        "0.5,  DOMESTIC,      5.20",
        "1.5,  DOMESTIC,      7.28",
        "2.0,  CONTINENTAL,   14.56",
        "2.01, CONTINENTAL,   15.86",
        "1.0,  INTERNATIONAL, 20.80"
    })
    void basicQuotesNonExpressNoPromo(String weight, Zone zone, String expected) {
        assertEquals(bd(expected), quote(weight, zone, false, "10.00", null));
    }

    // ---------- chargeableWeight ----------

    @ParameterizedTest
    @CsvSource({
        "1.2,   1.5",
        "1.5,   1.5",
        "0.1,   0.5",
        "0.5,   0.5",
        "0.51,  1.0",
        "2,     2.0",
        "20.1,  20.5",
        "29.99, 30.0"
    })
    void chargeableWeightRoundsUpToHalfKg(String input, String expected) {
        assertEquals(0, ShippingCostCalculator.chargeableWeight(bd(input)).compareTo(bd(expected)));
    }

    // ---------- Error handling ----------

    @Test
    void zeroWeightRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void negativeWeightRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("-1", Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    void weightAboveMaxRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("30.01", Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    void negativeSubtotalRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "-0.01", null));
    }

    @Test
    void internationalExpressRejected() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1", Zone.INTERNATIONAL, true, "10.00", null));
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1", Zone.INTERNATIONAL, true, "500.00", null));
    }

    @Test
    void unknownPromoRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "10.00", "BOGUS"));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "10.00", ""));
    }

    @Test
    void promoCodesAreCaseSensitive() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "10.00", "ship10"));
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "10.00", "Flat3"));
    }

    @Test
    void unknownPromoRejectedEvenWhenShippingWouldBeFree() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("1", Zone.DOMESTIC, false, "100.00", "BOGUS"));
    }

    @Test
    void nullArgumentsRejected() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(null, Zone.DOMESTIC, false, bd("10"), null));
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1"), null, false, bd("10"), null));
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1"), Zone.DOMESTIC, false, null, null));
    }

    @Test
    void validationOrderWeightBeforeInternationalExpress() {
        assertThrows(IllegalArgumentException.class,
                () -> quote("0", Zone.INTERNATIONAL, true, "10.00", null));
    }

    @Test
    void validationOrderInternationalExpressBeforePromo() {
        assertThrows(UnsupportedOperationException.class,
                () -> quote("1", Zone.INTERNATIONAL, true, "10.00", "BOGUS"));
    }
}
