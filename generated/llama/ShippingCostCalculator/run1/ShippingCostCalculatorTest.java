package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static org.junit.jupiter.api.Assertions.*;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calc = new ShippingCostCalculator();

    // helpers

    private static BigDecimal bd(String s) {
        return new BigDecimal(s);
    }

    private static BigDecimal bd(double d) {
        return BigDecimal.valueOf(d);
    }

    // chargeableWeight

    @ParameterizedTest
    @CsvSource({
            "0.1, 0.5",
            "0.5, 0.5",
            "0.51, 1.0",
            "1.0, 1.0",
            "1.2, 1.5",
            "1.5, 1.5",
            "1.51, 2.0",
            "2.0, 2.0",
            "20.0, 20.0",
            "20.01, 20.5",
            "29.9, 30.0",
            "30.0, 30.0"
    })
    @DisplayName("chargeableWeight rounds up to next 0.5")
    void chargeableWeightRoundsUp(String input, String expected) {
        assertEquals(0, bd(expected).compareTo(ShippingCostCalculator.chargeableWeight(bd(input))));
    }

    // normal behavior

    @Test
    @DisplayName("DOMESTIC 1kg basic cost")
    void domestic1kg() {
        // base = 5 + 1*1.2 = 6.2 ; *1.04 = 6.448 -> 6.45
        BigDecimal result = calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null);
        assertEquals(bd("6.45"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("DOMESTIC 1.2kg rounds to 1.5kg")
    void domestic1_2kg() {
        // 5+1.5*1.2=6.8 *1.04=7.072 ->7.07
        assertEquals(bd("7.07"), calc.quote(bd("1.2"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    @DisplayName("CONTINENTAL 2kg")
    void continental2kg() {
        // 9+2*2.5=14 *1.04=14.56
        assertEquals(bd("14.56"), calc.quote(bd("2"), ShippingCostCalculator.Zone.CONTINENTAL, false, bd("0"), null));
    }

    @Test
    @DisplayName("INTERNATIONAL 2kg")
    void international2kg() {
        // 15+2*4.75=24.5 *1.04=25.48
        assertEquals(bd("25.48"), calc.quote(bd("2"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("0"), null));
    }

    @Test
    @DisplayName("express multiplies by 1.5 before fuel")
    void express() {
        // DOMESTIC 1kg: 6.2*1.5=9.3*1.04=9.672 ->9.67
        assertEquals(bd("9.67"), calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), null));
        // CONTINENTAL 2kg express: 14*1.5=21*1.04=21.84
        assertEquals(bd("21.84"), calc.quote(bd("2"), ShippingCostCalculator.Zone.CONTINENTAL, true, bd("0"), null));
    }

    @Test
    @DisplayName("SHIP10 10% off before fuel")
    void ship10() {
        // DOMESTIC 1kg: 6.2*0.9=5.58*1.04=5.8032 ->5.80
        assertEquals(bd("5.80"), calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "SHIP10"));
    }

    @Test
    @DisplayName("FLAT3 3 off before fuel, floor at 0")
    void flat3() {
        // DOMESTIC 1kg: (6.2-3)=3.2*1.04=3.328 ->3.33
        assertEquals(bd("3.33"), calc.quote(bd("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "FLAT3"));
        // verify never negative - minimal cost still >=0
        BigDecimal small = calc.quote(bd("0.1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), "FLAT3");
        assertTrue(small.compareTo(BigDecimal.ZERO) >= 0);
        assertEquals(2, small.scale());
    }

    @Test
    @DisplayName("heavy surcharge only when actual weight >20")
    void heavySurcharge() {
        // exactly 20 -> no surcharge: 5+20*1.2=29*1.04=30.16
        assertEquals(bd("30.16"), calc.quote(bd("20"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
        // 20.01 -> chargeable 20.5, actual >20 so +10: 5+20.5*1.2=29.6+10=39.6*1.04=41.184 ->41.18
        assertEquals(bd("41.18"), calc.quote(bd("20.01"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
        // 20.5 -> same as above
        assertEquals(bd("41.18"), calc.quote(bd("20.5"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    @DisplayName("max weight 30 includes heavy surcharge")
    void maxWeight() {
        // 5+30*1.2=41+10=51*1.04=53.04
        assertEquals(bd("53.04"), calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    @DisplayName("free shipping DOMESTIC non-express >=75")
    void freeShipping() {
        assertEquals(bd("0.00"), calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75.00"), null));
        assertEquals(bd("0.00"), calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("100"), "SHIP10"));
        assertEquals(bd("0.00"), calc.quote(bd("30"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75"), "FLAT3"));
        assertEquals(2, calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75"), null).scale());
    }

    @Test
    @DisplayName("free shipping not applied when conditions not met")
    void freeShippingNotApplied() {
        // express -> not free
        assertNotEquals(bd("0.00"), calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("75"), null));
        // continental -> not free
        assertNotEquals(bd("0.00"), calc.quote(bd("1"), ShippingCostCalculator.Zone.CONTINENTAL, false, bd("75"), null));
        // international -> not free
        assertNotEquals(bd("0.00"), calc.quote(bd("1"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("100"), null));
        // subtotal just below threshold
        assertNotEquals(bd("0.00"), calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("74.99"), null));
    }

    @Test
    @DisplayName("order of operations: heavy + express + promo + fuel")
    void orderOfOperations() {
        // weight 21 DOMESTIC express SHIP10
        // chargeable 21, base 5+21*1.2=30.2, +10=40.2, *1.5=60.3, *0.9=54.27, *1.04=56.4408 ->56.44
        assertEquals(bd("56.44"), calc.quote(bd("21"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "SHIP10"));

        // weight 21 DOMESTIC express FLAT3
        // 40.2*1.5=60.3-3=57.3*1.04=59.592 ->59.59
        assertEquals(bd("59.59"), calc.quote(bd("21"), ShippingCostCalculator.Zone.DOMESTIC, true, bd("0"), "FLAT3"));
    }

    @Test
    @DisplayName("HALF_EVEN rounding via quote - 2.345 -> 2.34 and 2.355 -> 2.36 cases")
    void bankersRoundingViaQuote() {
        // INTERNATIONAL 2.5kg SHIP10: (15+2.5*4.75)=26.875*0.9=24.1875*1.04=25.155 -> HALF_EVEN 25.16 (5 preceding odd)
        BigDecimal r1 = calc.quote(bd("2.5"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("0"), "SHIP10");
        assertEquals(bd("25.16"), r1);

        // INTERNATIONAL 7.5kg SHIP10: (15+7.5*4.75)=50.625*0.9=45.5625*1.04=47.385 -> HALF_EVEN 47.38 (8 even)
        BigDecimal r2 = calc.quote(bd("7.5"), ShippingCostCalculator.Zone.INTERNATIONAL, false, bd("0"), "SHIP10");
        assertEquals(bd("47.38"), r2);
    }

    @Test
    @DisplayName("direct HALF_EVEN contract")
    void halfEvenContract() {
        assertEquals(bd("2.34"), bd("2.345").setScale(2, RoundingMode.HALF_EVEN));
        assertEquals(bd("2.36"), bd("2.355").setScale(2, RoundingMode.HALF_EVEN));
    }

    // error handling

    @Test
    @DisplayName("null args throw NPE")
    void nullChecks() {
        assertThrows(NullPointerException.class, () -> calc.quote(null, ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
        assertThrows(NullPointerException.class, () -> calc.quote(bd("1"), null, false, bd("0"), null));
        assertThrows(NullPointerException.class, () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, null, null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.01", "-1", "30.0000001", "31"})
    @DisplayName("invalid weight throws IllegalArgumentException")
    void invalidWeight(String w) {
        assertThrows(IllegalArgumentException.class, () -> calc.quote(bd(w), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null));
    }

    @Test
    @DisplayName("negative subtotal throws IllegalArgumentException")
    void invalidSubtotal() {
        assertThrows(IllegalArgumentException.class, () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("-0.01"), null));
    }

    @Test
    @DisplayName("INTERNATIONAL express throws UnsupportedOperationException")
    void internationalExpress() {
        assertThrows(UnsupportedOperationException.class, () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.INTERNATIONAL, true, bd("0"), null));
    }

    @ParameterizedTest
    @ValueSource(strings = {"SHIP", "ship10", "Ship10", "FLAT", "flat3", " SHIP10", "SHIP10 ", ""})
    @DisplayName("unknown promo code throws IllegalArgumentException, case-sensitive")
    void unknownPromo(String code) {
        assertThrows(IllegalArgumentException.class, () -> calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), code));
    }

    @Test
    @DisplayName("null promo code means no promo")
    void nullPromoIsNoPromo() {
        BigDecimal withNull = calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("0"), null);
        // 6.2*1.04=6.45 same as no promo baseline
        assertEquals(bd("6.45"), withNull);
    }

    @Test
    @DisplayName("result always scale 2")
    void scaleIs2() {
        for (ShippingCostCalculator.Zone z : ShippingCostCalculator.Zone.values()) {
            if (z == ShippingCostCalculator.Zone.INTERNATIONAL) {
                // skip express case
                BigDecimal r = calc.quote(bd("1"), z, false, bd("0"), null);
                assertEquals(2, r.scale(), "scale for " + z);
            } else {
                assertEquals(2, calc.quote(bd("1"), z, false, bd("0"), null).scale());
                assertEquals(2, calc.quote(bd("1"), z, true, bd("0"), null).scale());
            }
        }
        assertEquals(2, calc.quote(bd("1"), ShippingCostCalculator.Zone.DOMESTIC, false, bd("75"), null).scale());
    }
}
