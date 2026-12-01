package edu.neu.testgen;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static edu.neu.testgen.ShippingCostCalculator.Zone.CONTINENTAL;
import static edu.neu.testgen.ShippingCostCalculator.Zone.DOMESTIC;
import static edu.neu.testgen.ShippingCostCalculator.Zone.INTERNATIONAL;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShippingCostCalculatorTest {

    private final ShippingCostCalculator calculator = new ShippingCostCalculator();

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    // ------------------------------------------------------------------
    // Normal behaviour
    // ------------------------------------------------------------------

    @Test
    @DisplayName("DOMESTIC, non-express, subtotal below threshold: base + weight * rate + fuel")
    void domesticBasic() {
        BigDecimal result = calculator.quote(bd("1.2"), DOMESTIC, false, bd("50.00"), null);
        assertEquals(new BigDecimal("7.07"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("CONTINENTAL basic quote")
    void continentalBasic() {
        BigDecimal result = calculator.quote(bd("1.2"), CONTINENTAL, false, bd("0.00"), null);
        assertEquals(new BigDecimal("13.26"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("INTERNATIONAL basic quote")
    void internationalBasic() {
        BigDecimal result = calculator.quote(bd("1.2"), INTERNATIONAL, false, bd("0.00"), null);
        assertEquals(new BigDecimal("23.01"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("CONTINENTAL express quote")
    void continentalExpress() {
        BigDecimal result = calculator.quote(bd("10.0"), CONTINENTAL, true, bd("100.00"), null);
        assertEquals(new BigDecimal("53.04"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("Heavy surcharge applied when actual weight is strictly above 20 kg")
    void heavySurchargeApplied() {
        BigDecimal result = calculator.quote(bd("20.1"), DOMESTIC, false, bd("0.00"), null);
        assertEquals(new BigDecimal("41.18"), result);
    }

    @Test
    @DisplayName("No heavy surcharge at exactly 20 kg")
    void noHeavySurchargeAtBoundary() {
        BigDecimal result = calculator.quote(bd("20.0"), DOMESTIC, false, bd("0.00"), null);
        assertEquals(new BigDecimal("30.16"), result);
    }

    @Test
    @DisplayName("Maximum allowed weight of 30 kg is accepted and surcharged")
    void maximumWeightAccepted() {
        BigDecimal result = calculator.quote(bd("30"), DOMESTIC, false, bd("0.00"), null);
        assertEquals(new BigDecimal("53.04"), result);
    }

    // ------------------------------------------------------------------
    // Free shipping
    // ------------------------------------------------------------------

    @Test
    @DisplayName("DOMESTIC non-express at exactly 75.00 subtotal ships free with scale 2")
    void freeShippingAtThreshold() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, false, bd("75.00"), null);
        assertEquals(new BigDecimal("0.00"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("DOMESTIC non-express above threshold ships free")
    void freeShippingAboveThreshold() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, false, bd("100.00"), null);
        assertEquals(new BigDecimal("0.00"), result);
    }

    @Test
    @DisplayName("Free shipping ignores promo code and fuel surcharge")
    void freeShippingIgnoresPromoAndFuel() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, false, bd("75.00"), "SHIP10");
        assertEquals(new BigDecimal("0.00"), result);
        assertEquals(new BigDecimal("0.00"),
                calculator.quote(bd("5.0"), DOMESTIC, false, bd("75.00"), "FLAT3"));
    }

    @Test
    @DisplayName("DOMESTIC express does not qualify for free shipping")
    void expressDoesNotGetFreeShipping() {
        BigDecimal result = calculator.quote(bd("1.0"), DOMESTIC, true, bd("75.00"), null);
        assertEquals(new BigDecimal("9.67"), result);
    }

    @Test
    @DisplayName("CONTINENTAL does not qualify for free shipping")
    void continentalDoesNotGetFreeShipping() {
        BigDecimal result = calculator.quote(bd("1.0"), CONTINENTAL, false, bd("100.00"), null);
        // chargeable 1.0 -> 9.00 + 2.50 = 11.50 ; * 1.04 = 11.96
        assertEquals(new BigDecimal("11.96"), result);
    }

    // ------------------------------------------------------------------
    // Chargeable weight
    // ------------------------------------------------------------------

    @ParameterizedTest(name = "chargeableWeight({0}) = {1}")
    @CsvSource({
            "0.1,  0.5",
            "0.5,  0.5",
            "0.6,  1.0",
            "1.0,  1.0",
            "1.2,  1.5",
            "1.5,  1.5",
            "1.51, 2.0",
            "2.0,  2.0",
            "2.01, 2.5",
            "30,   30.0"
    })
    void chargeableWeightRoundsUpToNextHalfKg(String input, String expected) {
        assertEquals(new BigDecimal(expected),
                ShippingCostCalculator.chargeableWeight(bd(input)));
    }

    // ------------------------------------------------------------------
    // Promo codes
    // ------------------------------------------------------------------

    @Test
    @DisplayName("SHIP10 takes 10% off before the fuel surcharge")
    void ship10Promo() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, false, bd("50.00"), "SHIP10");
        assertEquals(new BigDecimal("10.30"), result);
        assertEquals(2, result.scale());
    }

    @Test
    @DisplayName("FLAT3 takes 3.00 off before the fuel surcharge")
    void flat3Promo() {
        BigDecimal result = calculator.quote(bd("1.0"), DOMESTIC, false, bd("50.00"), "FLAT3");
        assertEquals(new BigDecimal("3.33"), result);
    }

    @Test
    @DisplayName("FLAT3 on a small continental parcel")
    void flat3PromoContinental() {
        BigDecimal result = calculator.quote(bd("0.5"), CONTINENTAL, false, bd("0.00"), "FLAT3");
        // chargeable 0.5 -> 9.00 + 1.25 = 10.25 ; -3.00 = 7.25 ; * 1.04 = 7.54
        assertEquals(new BigDecimal("7.54"), result);
    }

    @Test
    @DisplayName("FLAT3 never drives the cost below zero")
    void flat3NeverNegative() {
        BigDecimal result = calculator.quote(bd("0.5"), DOMESTIC, false, bd("0.00"), "FLAT3");
        assertTrue(result.signum() >= 0);
        assertEquals(new BigDecimal("2.70"), result);
    }

    @Test
    @DisplayName("Express and promo combine in the documented order")
    void expressWithShip10() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, true, bd("50.00"), "SHIP10");
        // base 11.00 -> *1.5 = 16.50 -> *0.9 = 14.85 -> *1.04 = 15.444 -> 15.44
        assertEquals(new BigDecimal("15.44"), result);
    }

    @Test
    @DisplayName("null promo code means no discount")
    void nullPromoCodeIsAllowed() {
        assertEquals(new BigDecimal("7.07"),
                calculator.quote(bd("1.2"), DOMESTIC, false, bd("50.00"), null));
    }

    // ------------------------------------------------------------------
    // Rounding
    // ------------------------------------------------------------------

    @Test
    @DisplayName("Result is rounded once at the end and has scale 2")
    void resultIsAlwaysScaleTwo() {
        BigDecimal result = calculator.quote(bd("5.0"), DOMESTIC, false, bd("50.00"), "SHIP10");
        assertEquals(2, result.scale());
        assertEquals(new BigDecimal("10.30"), result);
    }

    // ------------------------------------------------------------------
    // Validation errors
    // ------------------------------------------------------------------

    @Test
    void nullWeightThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(null, DOMESTIC, false, bd("10.00"), null));
    }

    @Test
    void nullZoneThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(bd("1.0"), null, false, bd("10.00"), null));
    }

    @Test
    void nullSubtotalThrowsNullPointerException() {
        assertThrows(NullPointerException.class,
                () -> calculator.quote(bd("1.0"), DOMESTIC, false, null, null));
    }

    @ParameterizedTest(name = "weight {0} kg is rejected")
    @ValueSource(strings = {"0", "0.0", "-0.5", "-1", "30.001", "31", "100"})
    void invalidWeightsThrowIllegalArgumentException(String weight) {
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote(bd(weight), DOMESTIC, false, bd("10.00"), null));
    }

    @ParameterizedTest(name = "subtotal {0} is rejected")
    @ValueSource(strings = {"-0.01", "-1", "-100.00"})
    void negativeSubtotalThrowsIllegalArgumentException(String subtotal) {
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote(bd("1.0"), DOMESTIC, false, bd(subtotal), null));
    }

    @Test
    void zeroSubtotalIsValid() {
        assertEquals(new BigDecimal("7.07"),
                calculator.quote(bd("1.2"), DOMESTIC, false, bd("0.00"), null));
    }

    @Test
    void internationalExpressThrowsUnsupportedOperationException() {
        assertThrows(UnsupportedOperationException.class,
                () -> calculator.quote(bd("1.0"), INTERNATIONAL, true, bd("10.00"), null));
    }

    @Test
    void internationalNonExpressIsAllowed() {
        assertEquals(new BigDecimal("23.01"),
                calculator.quote(bd("1.2"), INTERNATIONAL, false, bd("10.00"), null));
    }

    @ParameterizedTest(name = "promo code ''{0}'' is unknown")
    @ValueSource(strings = {"SHIP20", "ship10", "Ship10", "FLAT30", "flat3", "", " ", "FREE"})
    void unknownPromoCodesThrowIllegalArgumentException(String promo) {
        assertThrows(IllegalArgumentException.class,
                () -> calculator.quote(bd("1.0"), DOMESTIC, false, bd("10.00"), promo));
    }

    @Test
    @DisplayName("Promo codes are case-sensitive: exact SHIP10 and FLAT3 accepted")
    void promoCodeCaseSensitivity() {
        assertEquals(new BigDecimal("10.30"),
                calculator.quote(bd("5.0"), DOMESTIC, false, bd("50.00"), "SHIP10"));
        assertEquals(new BigDecimal("3.33"),
                calculator.quote(bd("1.0"), DOMESTIC, false, bd("50.00"), "FLAT3"));
    }

    @Nested
    class BoundaryValues {

        @Test
        void weightJustAboveZero() {
            // chargeable 0.1 -> 0.5 ; 5.00 + 0.60 = 5.60 ; * 1.04 = 5.824 -> 5.82
            assertEquals(new BigDecimal("5.82"),
                    calculator.quote(bd("0.1"), DOMESTIC, false, bd("0.00"), null));
        }

        @Test
        void weightExactlyThirtyIsAccepted() {
            assertEquals(new BigDecimal("53.04"),
                    calculator.quote(bd("30"), DOMESTIC, false, bd("0.00"), null));
        }

        @Test
        void weightJustAboveThirtyIsRejected() {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("30.0001"), DOMESTIC, false, bd("0.00"), null));
        }

        @Test
        void heavyThresholdExactlyTwentyIsNotSurcharged() {
            BigDecimal atThreshold = calculator.quote(bd("20"), DOMESTIC, false, bd("0.00"), null);
            BigDecimal aboveThreshold = calculator.quote(bd("20.1"), DOMESTIC, false, bd("0.00"), null);
            assertEquals(new BigDecimal("30.16"), atThreshold);
            assertEquals(new BigDecimal("41.18"), aboveThreshold);
        }

        @Test
        void freeShippingThresholdBoundary() {
            assertEquals(new BigDecimal("0.00"),
                    calculator.quote(bd("1.0"), DOMESTIC, false, bd("75.00"), null));
            // just below threshold is charged
            assertTrue(calculator.quote(bd("1.0"), DOMESTIC, false, bd("74.99"), null).signum() > 0);
        }
    }
}
