package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.*;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

// Validation suite (not an experimental baseline).
class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calc = new ShippingCostCalculator();

    private BigDecimal quote(String kg, Zone zone, boolean express, String subtotal, String promo) {
        return calc.quote(new BigDecimal(kg), zone, express, new BigDecimal(subtotal), promo);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NONE", value = {
            // weight, zone, express, subtotal, promo, expected
            "1.2, DOMESTIC, false, 10, NONE, 7.07",          // (5 + 1.5*1.2) * 1.04 = 7.072
            "0.1, CONTINENTAL, false, 0, NONE, 10.66",       // (9 + 0.5*2.5) * 1.04 = 10.66
            "2, CONTINENTAL, true, 0, NONE, 21.84",          // (9 + 5) * 1.5 * 1.04
            "20, DOMESTIC, false, 0, NONE, 30.16",           // no heavy surcharge at exactly 20
            "20.1, DOMESTIC, false, 0, NONE, 41.18",         // (5 + 20.5*1.2 + 10) * 1.04 = 41.184
            "7.5, INTERNATIONAL, false, 0, SHIP10, 47.38",   // tie 47.385 -> HALF_EVEN
            "1, DOMESTIC, false, 0, FLAT3, 3.33",            // (6.2 - 3.00) * 1.04 = 3.328
            "1, DOMESTIC, true, 75, NONE, 9.67",             // express is never free
            "1, DOMESTIC, false, 75.00, SHIP10, 0.00",       // free at exactly 75
            "1, DOMESTIC, false, 74.99, NONE, 6.45",         // 6.2 * 1.04 = 6.448
            "30, CONTINENTAL, false, 0, NONE, 97.76"})       // (9 + 75 + 10) * 1.04
    void quotes(String kg, Zone zone, boolean express, String subtotal, String promo, String expected) {
        assertEquals(new BigDecimal(expected), quote(kg, zone, express, subtotal, promo));
    }

    @Test
    void validation() {
        assertThrows(IllegalArgumentException.class, () -> quote("0", Zone.DOMESTIC, false, "0", null));
        assertThrows(IllegalArgumentException.class, () -> quote("30.01", Zone.DOMESTIC, false, "0", null));
        assertThrows(IllegalArgumentException.class, () -> quote("1", Zone.DOMESTIC, false, "-0.01", null));
        assertThrows(IllegalArgumentException.class, () -> quote("1", Zone.DOMESTIC, false, "0", "ship10"));
        assertThrows(UnsupportedOperationException.class, () -> quote("1", Zone.INTERNATIONAL, true, "0", null));
        assertThrows(NullPointerException.class, () -> calc.quote(null, Zone.DOMESTIC, false, BigDecimal.ZERO, null));
        assertEquals(2, quote("1", Zone.CONTINENTAL, false, "0", null).scale());
    }
}
