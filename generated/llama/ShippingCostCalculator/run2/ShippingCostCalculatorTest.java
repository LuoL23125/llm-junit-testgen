package edu.neu.testgen;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calc = new ShippingCostCalculator();

    // helper
    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    // [STRIPPED 65 bytes]
    // chargeableWeight - static package-private
    // [STRIPPED 65 bytes]
    @Test
    @DisplayName("chargeableWeight rounds up to next 0.5")
    void chargeableWeightRounding() {
        assertEquals(bd("1.5"), ShippingCostCalculator.chargeableWeight(bd("1.2")));
        assertEquals(bd("1.5"), ShippingCostCalculator.chargeableWeight(bd("1.5")));
        assertEquals(bd("0.5"), ShippingCostCalculator.chargeableWeight(bd("0.1")));
        assertEquals(bd("0.5"), ShippingCostCalculator.chargeableWeight(bd("0.5")));
        assertEquals(bd("1.0"), ShippingCostCalculator.chargeableWeight(bd("0.6")));
        assertEquals(bd("1.0"), ShippingCostCalculator.chargeableWeight(bd("1.0")));
        assertEquals(bd("20.5"), ShippingCostCalculator.chargeableWeight(bd("20.01")));
        assertEquals(bd("20.0"), ShippingCostCalculator.chargeableWeight(bd("20.0")));
        assertEquals(bd("30.0"), ShippingCostCalculator.chargeableWeight(bd("30.0")));
        assertEquals(bd("0.5"), ShippingCostCalculator.chargeableWeight(bd("0.0001")));
    }

    // [STRIPPED 65 bytes]
    // validation / error handling
    // [STRIPPED 65 bytes]
    @Test
    void nullWeightThrowsNPE() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(null, ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    void nullZoneThrowsNPE() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1"), null, false, bd("0"), null));
    }

    @Test
    void nullSubtotalThrowsNPE() {
        assertThrows(NullPointerException.class,
                () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "0.00", "-0.1", "-1", "30.0000001", "31", "100"})
    void weightOutOfRangeThrowsIAE(String w) {
        assertThrows(IllegalArgumentException.class,
                () -> calc.quote(bd(w), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    void maxWeightAllowed() {
        // should not throw
        BigDecimal result = calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null);
        assertNotNull(result);
        assertEquals(2, result.scale());
    }

    @Test
    void negativeSubtotalThrows() {
        assertThrows(IllegalArgumentException.class,
                () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("-0.01"), null));
    }

    @Test
    void internationalExpressThrowsUnsupported() {
        assertThrows(UnsupportedOperationException.class,
                () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.INTERNATIONAL, true, bd("0"), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SHIP", "ship10", "Ship10", "FLAT", "flat3", "FLAT3 ", " SHIP10", ""})
    void unknownPromoThrows(String code) {
        assertThrows(IllegalArgumentException.class,
                () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), code));
    }

    @Test
    void nullPromoIsAllowed() {
        assertDoesNotThrow(() -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    // [STRIPPED 65 bytes]
    // free shipping
    // [STRIPPED 65 bytes]
    @Test
    void freeShippingDomesticNonExpressAtThreshold() {
        BigDecimal result = calc.quote(bd("1.2"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75.00"), null);
        assertEquals(bd("0.00"), result);
        assertEquals(2, result.scale());
    }

    @Test
    void freeShippingAboveThreshold() {
        assertEquals(bd("0.00"),
                calc.quote(bd("10"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("100.00"), null));
    }

    @Test
    void freeShippingIgnoredWhenExpress() {
        BigDecimal result = calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("75.00"), null);
        assertNotEquals(bd("0.00"), result);
        // 5+1.5*1.2=6.8 *1.5=10.2 *1.04=10.608 -> 10.61
        assertEquals(bd("10.61"), result);
    }

    @Test
    void freeShippingIgnoredForContinental() {
        BigDecimal result = calc.quote(bd("1.5"), ShippingCostCalculator.Zone.CONTINENTAL, false, bd("75.00"), null);
        assertNotEquals(bd("0.00"), result);
        assertEquals(bd("13.26"), result);
    }

    @Test
    void freeShippingIgnoredForInternational() {
        BigDecimal result = calc.quote(bd("1.5"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("75.00"), null);
        assertNotEquals(bd("0.00"), result);
    }

    @Test
    void freeShippingBelowThresholdNotFree() {
        BigDecimal result = calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("74.99"), null);
        assertNotEquals(bd("0.00"), result);
        assertEquals(bd("7.07"), result); // 6.8 *1.04=7.072 ->7.07
    }

    @Test
    void freeShippingEvenWithPromoCodeStillZero() {
        assertEquals(bd("0.00"),
                calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75"), "SHIP10"));
        assertEquals(bd("0.00"),
                calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75"), "FLAT3"));
    }

    // [STRIPPED 65 bytes]
    // base cost + fuel
    // [STRIPPED 65 bytes]
    @ParameterizedTest
    @CsvSource({
        // weight, zone, express, subtotal, promo, expected
        "1.2, DOMESTIC, false, 0, , 7.07",
        "0.1, DOMESTIC, false, 0, , 5.82",
        "1.5, DOMESTIC, false, 0, , 7.07",
        "1.5, CONTINENTAL, false, 0, , 13.26",
        "1.5, INTERNATIONAL, false, 0, , 23.01"
    })
    void baseCostWithFuel(String w, ShippingCostCalculator.Zone zone, boolean express, String subtotal, String promo, String expected) {
        String p = (promo == null || promo.isBlank()) ? null : promo;
        BigDecimal result = calc.quote(bd(w), zone, express, bd(subtotal), p);
        assertEquals(bd(expected), result);
    }

    // [STRIPPED 65 bytes]
    // heavy surcharge
    // [STRIPPED 65 bytes]
    @Test
    void heavySurchargeNotAppliedAt20() {
        // weight 20 exactly, chargeable 20, base 5+24=29, no surcharge, *1.04=30.16
        assertEquals(bd("30.16"),
                calc.quote(bd("20"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    void heavySurchargeAppliedJustAbove20() {
        // 20.01 -> chargeable 20.5, base 5+24.6=29.6+10=39.6*1.04=41.184 ->41.18
        assertEquals(bd("41.18"),
                calc.quote(bd("20.01"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    void heavySurchargeContinental() {
        // 25 kg, chargeable 25, base 9+62.5=71.5+10=81.5*1.04=84.76
        assertEquals(bd("84.76"),
                calc.quote(bd("25"), ShippingCostCalculator.Zone.CONTINENTAL, false, bd("0"), null));
    }

    @Test
    void heavySurchargeInternational() {
        // 21 kg, chargeable 21, base 15+99.75=114.75+10=124.75*1.04=129.74
        assertEquals(bd("129.74"),
                calc.quote(bd("21"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("0"), null));
    }

    @Test
    void maxWeightWithHeavy() {
        // 30 kg DOMESTIC: 5+36=41+10=51*1.04=53.04
        assertEquals(bd("53.04"),
                calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    // [STRIPPED 65 bytes]
    // express
    // [STRIPPED 65 bytes]
    @Test
    void expressFactorDomestic() {
        assertEquals(bd("10.61"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), null));
    }

    @Test
    void expressFactorContinental() {
        // 12.75*1.5=19.125*1.04=19.89
        assertEquals(bd("19.89"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.CONTINENTAL, true, bd("0"), null));
    }

    @Test
    void expressWithHeavy() {
        // 20.01 DOMESTIC: 39.6*1.5=59.4*1.04=61.776 ->61.78
        assertEquals(bd("61.78"),
                calc.quote(bd("20.01"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), null));
    }

    // [STRIPPED 65 bytes]
    // promo codes
    // [STRIPPED 65 bytes]
    @Test
    void promoShip10() {
        // 6.8 *0.9=6.12*1.04=6.3648 ->6.36
        assertEquals(bd("6.36"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "SHIP10"));
    }

    @Test
    void promoFlat3() {
        // 6.8-3=3.8*1.04=3.952 ->3.95
        assertEquals(bd("3.95"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "FLAT3"));
    }

    @Test
    void promoShip10WithExpress() {
        // 6.8*1.5=10.2*0.9=9.18*1.04=9.5472 ->9.55 (HALF_EVEN: 9.5472 ->9.55)
        assertEquals(bd("9.55"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "SHIP10"));
    }

    @Test
    void promoFlat3WithExpress() {
        // 10.2-3=7.2*1.04=7.488 ->7.49
        assertEquals(bd("7.49"),
                calc.quote(bd("1.5"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "FLAT3"));
    }

    @Test
    void promoFlat3NeverBelowZeroLogic() {
        // Ensure FLAT3 caps at zero before fuel: even if cost is low, result >=0
        // The cheapest possible cost before promo is 5.6 (DOMESTIC 0.1kg) -> still >3
        // So we test the capping path via direct evaluation: cost -3 capped to zero -> fuel -> zero
        // Using the public API we verify result is never negative
        BigDecimal result = calc.quote(bd("0.1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "FLAT3");
        assertTrue(result.compareTo(BigDecimal.ZERO) >= 0);
        // 5.6-3=2.6*1.04=2.70
        assertEquals(bd("2.70"), result);
    }

    @Test
    void promoFlat3HeavyAndExpress() {
        // DOMESTIC 30kg: 51*1.5=76.5-3=73.5*1.04=76.44
        assertEquals(bd("76.44"),
                calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "FLAT3"));
    }

    @Test
    void promoShip10HeavyAndExpress() {
        // 51*1.5=76.5*0.9=68.85*1.04=71.604 ->71.60
        assertEquals(bd("71.60"),
                calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "SHIP10"));
    }

    // [STRIPPED 65 bytes]
    // rounding and scale
    // [STRIPPED 65 bytes]
    @Test
    void resultAlwaysScale2() {
        BigDecimal[] weights = {bd("0.1"), bd("1.2"), bd("2.33"), bd("20.01"), bd("30")};
        for (BigDecimal w : weights) {
            for (ShippingCostCalculator.Zone z : ShippingCostCalculator.Zone.values()) {
                boolean[] expressOptions = z == ShippingCostCalculator.Zone.INTERNATIONAL ? new boolean[]{false} : new boolean[]{false, true};
                for (boolean ex : expressOptions) {
                    BigDecimal r = calc.quote(w, z, ex, bd("0"), null);
                    assertEquals(2, r.scale(), "scale should be 2 for weight " + w + " zone " + z + " express " + ex);
                }
            }
        }
    }

    @Test
    void bankersRoundingHalfEven() {
        // Directly test HALF_EVEN semantics used at the end of quote()
        // 2.345 -> 2.34 (even), 2.355 -> 2.36 (even)
        assertEquals(bd("2.34"), bd("2.345").setScale(2, RoundingMode.HALF_EVEN));
        assertEquals(bd("2.36"), bd("2.355").setScale(2, RoundingMode.HALF_EVEN));
        assertEquals(bd("2.34"), bd("2.335").setScale(2, RoundingMode.HALF_EVEN));
        assertEquals(bd("2.36"), bd("2.325").setScale(2, RoundingMode.HALF_EVEN));
    }

    @Test
    void roundingEdgeFuelFactor() {
        // 5.60 *1.04 =5.824 ->5.82, 7.072->7.07, 10.608->10.61
        assertEquals(bd("5.82"), calc.quote(bd("0.1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
        assertEquals(bd("7.07"), calc.quote(bd("1.2"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    // [STRIPPED 65 bytes]
    // order of operations / integration
    // [STRIPPED 65 bytes]
    @Test
    void fullOrderHeavyExpressPromoFuel() {
        // Manual calc: weight 22.1kg -> chargeable 22.5
        // CONTINENTAL base 9 + 22.5*2.5=9+56.25=65.25 +10 heavy=75.25 *1.5 express=112.875 *0.9 SHIP10=101.5875 *1.04 fuel=105.651 ->105.65
        BigDecimal result = calc.quote(bd("22.1"), ShippingCostCalculator.Zone.CONTINENTAL, true, bd("10"), "SHIP10");
        assertEquals(bd("105.65"), result);
    }

    @Test
    void continentalWithFlat3Integration() {
        // 1.2kg CONTINENTAL: chargeable 1.5, base 12.75-3=9.75*1.04=10.14
        assertEquals(bd("10.14"),
                calc.quote(bd("1.2"), ShippingCostCalculator.Zone.CONTINENTAL, false, bd("0"), "FLAT3"));
    }

    @Test
    void internationalNoExpressWithPromo() {
        // INTERNATIONAL 2kg: chargeable 2, base 15+9.5=24.5*0.9=22.05*1.04=22.932 ->22.93
        assertEquals(bd("22.93"),
                calc.quote(bd("2"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("0"), "SHIP10"));
    }

    @Test
    void zeroSubtotalNotFreeUnlessThreshold() {
        assertNotEquals(bd("0.00"),
                calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
        assertEquals(bd("0.00"),
                calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75.00"), null));
    }
}
