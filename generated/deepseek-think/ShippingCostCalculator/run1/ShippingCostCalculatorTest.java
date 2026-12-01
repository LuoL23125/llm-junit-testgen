```java
package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShippingCostCalculatorTest {

    private static final ShippingCostCalculator CALC = new ShippingCostCalculator();

    private static BigDecimal quote(String weightKg, ShippingCostCalculator.Zone zone,
                                    boolean express, String orderSubtotal, String promoCode) {
        return CALC.quote(new BigDecimal(weightKg), zone, express, new BigDecimal(orderSubtotal), promoCode);
    }

    private static void assertMoney(String expected, BigDecimal actual) {
        assertNotNull(actual);
        assertEquals(2, actual.scale(), "result must have scale 2 but was " + actual);
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    // ------------------------------------------------------------------
    // Normal behaviour
    // ------------------------------------------------------------------

    @Test
    @DisplayName("DOMESTIC, 1.2 kg -> chargeable 1.5 kg, no surcharges")
    void domesticBasic() {
        // 5.00 + 1.5 * 1.20 = 6.80 ; 6.80 * 1.04 = 7.072 -> 7.07
        assertMoney("7.07", quote("1.2", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("CONTINENTAL, 3.0 kg")
    void continentalBasic() {
        // 9.00 + 3.0 * 2.50 = 16.50 ; 16.50 * 1.04 = 17.16
        assertMoney("17.16", quote("3.0", ShippingCostCalculator.Zone.CONTINENTAL, false, "10.00", null));
    }

    @Test
    @DisplayName("INTERNATIONAL, 2.0 kg")
    void internationalBasic() {
        // 15.00 + 2.0 * 4.75 = 24.50 ; 24.50 * 1.04 = 25.48
        assertMoney("25.48", quote("2.0", ShippingCostCalculator.Zone.INTERNATIONAL, false, "0.00", null));
    }

    @Test
    @DisplayName("Express multiplier is applied before the fuel surcharge")
    void expressContinental() {
        // 9.00 + 1.0 * 2.50 = 11.50 ; * 1.5 = 17.25 ; * 1.04 = 17.94
        assertMoney("17.94", quote("1.0", ShippingCostCalculator.Zone.CONTINENTAL, true, "10.00", null));
    }

    @Test
    @DisplayName("Express domestic")
    void expressDomestic() {
        // 5.00 + 1.0 * 1.20 = 6.20 ; * 1.5 = 9.30 ; * 1.04 = 9.672 -> 9.67
        assertMoney("9.67", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "10.00", null));
    }

    @Test
    @DisplayName("Intermediate value with three decimals is rounded once at the end")
    void threeDecimalIntermediate() {
        // chargeable 0.5 ; 9.00 + 0.5 * 2.50 = 10.25 ; * 1.5 = 15.375 ; * 1.04 = 15.99
        assertMoney("15.99", quote("0.1", ShippingCostCalculator.Zone.CONTINENTAL, true, "10.00", null));
    }

    @Test
    @DisplayName("SHIP10 takes 10% off")
    void ship10Promo() {
        // 6.20 * 0.90 = 5.58 ; * 1.04 = 5.8032 -> 5.80
        assertMoney("5.80", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", "SHIP10"));
    }

    @Test
    @DisplayName("SHIP10 applied on a three-decimal intermediate")
    void ship10PromoContinental() {
        // 10.25 * 0.90 = 9.225 ; * 1.04 = 9.594 -> 9.59
        assertMoney("9.59", quote("0.1", ShippingCostCalculator.Zone.CONTINENTAL, false, "10.00", "SHIP10"));
    }

    @Test
    @DisplayName("FLAT3 subtracts 3.00")
    void flat3Promo() {
        // 6.20 - 3.00 = 3.20 ; * 1.04 = 3.328 -> 3.33
        assertMoney("3.33", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", "FLAT3"));
    }

    @Test
    @DisplayName("FLAT3 never drives the cost below zero")
    void flat3NeverNegative() {
        // Cheapest possible base cost is 5.00 + 0.5 * 1.20 = 5.60, so 5.60 - 3.00 = 2.60 -> 2.704 -> 2.70
        assertMoney("2.70", quote("0.1", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", "FLAT3"));
    }

    @Test
    @DisplayName("Promo codes are applied after express, before fuel")
    void promoAfterExpress() {
        // 6.20 * 1.5 = 9.30 ; * 0.90 = 8.37 ; * 1.04 = 8.7048 -> 8.70
        assertMoney("8.70", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "10.00", "SHIP10"));
    }

    // ------------------------------------------------------------------
    // Chargeable weight
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "{0} kg -> {1} kg")
    @CsvSource({
            "0.1,  0.5",
            "0.5,  0.5",
            "0.6,  1.0",
            "1.0,  1.0",
            "1.2,  1.5",
            "1.5,  1.5",
            "1.51, 2.0",
            "2.0,  2.0",
            "20.0, 20.0",
            "30.0, 30.0"
    })
    void chargeableWeightRoundsUpToHalfKg(String weight, String expected) {
        BigDecimal actual = ShippingCostCalculator.chargeableWeight(new BigDecimal(weight));
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "expected " + expected + " but was " + actual);
    }

    // ------------------------------------------------------------------
    // Free shipping
    // ------------------------------------------------------------------

    @Test
    @DisplayName("DOMESTIC non-express at exactly the threshold ships free")
    void freeShippingAtThreshold() {
        assertMoney("0.00", quote("5.0", ShippingCostCalculator.Zone.DOMESTIC, false, "75.00", null));
    }

    @Test
    @DisplayName("Free shipping ignores promo codes and the fuel surcharge")
    void freeShippingIgnoresPromo() {
        assertMoney("0.00", quote("5.0", ShippingCostCalculator.Zone.DOMESTIC, false, "100.00", "SHIP10"));
        assertMoney("0.00", quote("5.0", ShippingCostCalculator.Zone.DOMESTIC, false, "100.00", "FLAT3"));
    }

    @Test
    @DisplayName("Free shipping does not apply below the threshold")
    void noFreeShippingBelowThreshold() {
        // 74.99 -> 5.00 + 1.0 * 1.20 = 6.20 ; * 1.04 = 6.448 -> 6.45
        assertMoney("6.45", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "74.99", null));
    }

    @Test
    @DisplayName("Free shipping does not apply to express domestic parcels")
    void noFreeShippingWhenExpress() {
        // 6.20 * 1.5 = 9.30 ; * 1.04 = 9.672 -> 9.67
        assertMoney("9.67", quote("1.0", ShippingCostCalculator.Zone.DOMESTIC, true, "100.00", null));
    }

    @Test
    @DisplayName("Free shipping does not apply to non-domestic zones")
    void noFreeShippingForContinental() {
        // 9.00 + 1.0 * 2.50 = 11.50 ; * 1.04 = 11.96
        assertMoney("11.96", quote("1.0", ShippingCostCalculator.Zone.CONTINENTAL, false, "100.00", null));
    }

    // ------------------------------------------------------------------
    // Heavy surcharge and limits
    // ------------------------------------------------------------------

    @Test
    @DisplayName("No heavy surcharge at exactly 20 kg")
    void noHeavySurchargeAtExactly20() {
        // 5.00 + 20.0 * 1.20 = 29.00 ; * 1.04 = 30.16
        assertMoney("30.16", quote("20.0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("Heavy surcharge applies strictly above 20 kg")
    void heavySurchargeAbove20() {
        // chargeable 20.5 ; 5.00 + 20.5 * 1.20 = 29.60 ; + 10.00 = 39.60 ; * 1.04 = 41.184 -> 41.18
        assertMoney("41.18", quote("20.5", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("Heavy surcharge uses the actual weight, not the chargeable weight")
    void heavySurchargeUsesActualWeight() {
        // 20.1 -> chargeable 20.5 ; 5.00 + 24.60 = 29.60 ; + 10.00 = 39.60 ; * 1.04 = 41.184 -> 41.18
        assertMoney("41.18", quote("20.1", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("Maximum allowed weight of 30 kg")
    void maximumWeight() {
        // chargeable 30.0 ; 5.00 + 36.00 = 41.00 ; + 10.00 = 51.00 ; * 1.04 = 53.04
        assertMoney("53.04", quote("30.0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("Minimum allowed weight of 0.1 kg rounds up to 0.5 kg chargeable")
    void minimumWeight() {
        // 5.00 + 0.5 * 1.20 = 5.60 ; * 1.04 = 5.824 -> 5.82
        assertMoney("5.82", quote("0.1", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
    }

    @Test
    @DisplayName("Zero order subtotal is allowed")
    void zeroSubtotalAllowed() {
        assertMoney("7.07", quote("1.2", ShippingCostCalculator.Zone.DOMESTIC, false, "0.00", null));
    }

    // ------------------------------------------------------------------
    // Null argument handling
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Null arguments throw NullPointerException")
    class NullArguments {

        @Test
        void nullWeight() {
            assertThrows(NullPointerException.class, () -> CALC.quote(
                    null, ShippingCostCalculator.Zone.DOMESTIC, false, new BigDecimal("10.00"), null));
        }

        @Test
        void nullZone() {
            assertThrows(NullPointerException.class, () -> CALC.quote(
                    new BigDecimal("1.0"), null, false, new BigDecimal("10.00"), null));
        }

        @Test
        void nullSubtotal() {
            assertThrows(NullPointerException.class, () -> CALC.quote(
                    new BigDecimal("1.0"), ShippingCostCalculator.Zone.DOMESTIC, false, null, null));
        }
    }

    // ------------------------------------------------------------------
    // Invalid weight
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Invalid weight throws IllegalArgumentException")
    class InvalidWeight {

        @ParameterizedTest(name = "weight {0}")
        @CsvSource({"0.0", "-0.01", "-5", "30.01", "100"})
        void invalidWeight(String weight) {
            assertThrows(IllegalArgumentException.class, () -> quote(
                    weight, ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
        }

        @Test
        void zeroWeight() {
            assertThrows(IllegalArgumentException.class, () -> quote(
                    "0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", null));
        }
    }

    // ------------------------------------------------------------------
    // Invalid subtotal
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Negative subtotal throws IllegalArgumentException")
    void negativeSubtotal() {
        assertThrows(IllegalArgumentException.class, () -> quote(
                "1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "-0.01", null));
    }

    // ------------------------------------------------------------------
    // Unsupported combination
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Express international is unsupported")
    void expressInternationalUnsupported() {
        assertThrows(UnsupportedOperationException.class, () -> quote(
                "1.0", ShippingCostCalculator.Zone.INTERNATIONAL, true, "10.00", null));
    }

    @Test
    @DisplayName("International is fine when not express")
    void internationalNonExpressAllowed() {
        assertMoney("25.48", quote("2.0", ShippingCostCalculator.Zone.INTERNATIONAL, false, "10.00", null));
    }

    // ------------------------------------------------------------------
    // Promo code validation
    // ------------------------------------------------------------------

    @Nested
    @DisplayName("Promo code validation")
    class PromoValidation {

        @ParameterizedTest(name = "promo \"{0}\"")
        @CsvSource({"ship10", "Ship10", "SHIP10 ", " FLAT3", "flat3", "SHIP20", "FREE", "''"})
        void unknownOrWrongCasePromo(String promo) {
            assertThrows(IllegalArgumentException.class, () -> quote(
                    "1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "10.00", promo));
        }

        @Test
        @DisplayName("Promo validation happens before the free-shipping short circuit")
        void promoValidatedBeforeFreeShipping() {
            assertThrows(IllegalArgumentException.class, () -> quote(
                    "1.0", ShippingCostCalculator.Zone.DOMESTIC, false, "100.00", "BOGUS"));
        }
    }
}
```
