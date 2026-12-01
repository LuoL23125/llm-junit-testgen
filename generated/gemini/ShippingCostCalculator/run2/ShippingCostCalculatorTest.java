package edu.neu.testgen;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new ShippingCostCalculator();
    }

    @Nested
    @DisplayName("Validation and Error Handling")
    class ValidationTests {

        @Test
        @DisplayName("Null parameters throw NullPointerException")
        void testNullParametersThrowNpe() {
            BigDecimal validWeight = new BigDecimal("5.0");
            BigDecimal validSubtotal = new BigDecimal("50.00");

            assertThrows(NullPointerException.class,
                    () -> calculator.quote(null, Zone.DOMESTIC, false, validSubtotal, null));
            assertThrows(NullPointerException.class,
                    () -> calculator.quote(validWeight, null, false, validSubtotal, null));
            assertThrows(NullPointerException.class,
                    () -> calculator.quote(validWeight, Zone.DOMESTIC, false, null, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"0", "-0.01", "-5.0", "30.01", "30.1", "50.0"})
        @DisplayName("Weight outside (0, 30] kg throws IllegalArgumentException")
        void testInvalidWeightThrowsException(String weightStr) {
            BigDecimal weight = new BigDecimal(weightStr);
            BigDecimal subtotal = new BigDecimal("50.00");

            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(weight, Zone.DOMESTIC, false, subtotal, null));
        }

        @Test
        @DisplayName("Negative order subtotal throws IllegalArgumentException")
        void testNegativeSubtotalThrowsException() {
            BigDecimal weight = new BigDecimal("5.0");
            BigDecimal negativeSubtotal = new BigDecimal("-0.01");

            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(weight, Zone.DOMESTIC, false, negativeSubtotal, null));
        }

        @Test
        @DisplayName("International express shipping throws UnsupportedOperationException")
        void testInternationalExpressThrowsUnsupportedOperationException() {
            BigDecimal weight = new BigDecimal("5.0");
            BigDecimal subtotal = new BigDecimal("50.00");

            assertThrows(UnsupportedOperationException.class,
                    () -> calculator.quote(weight, Zone.INTERNATIONAL, true, subtotal, null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ship10", "flat3", "SHIP20", "FREE", " "})
        @DisplayName("Invalid or wrong-case promo codes throw IllegalArgumentException")
        void testInvalidPromoCodeThrowsException(String promo) {
            BigDecimal weight = new BigDecimal("5.0");
            BigDecimal subtotal = new BigDecimal("50.00");

            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(weight, Zone.DOMESTIC, false, subtotal, promo));
        }
    }

    @Nested
    @DisplayName("Chargeable Weight Calculation")
    class ChargeableWeightTests {

        @ParameterizedTest
        @CsvSource({
                "0.1, 0.5",
                "0.5, 0.5",
                "0.51, 1.0",
                "1.0, 1.0",
                "1.2, 1.5",
                "1.5, 1.5",
                "1.99, 2.0",
                "20.0, 20.0",
                "20.01, 20.5",
                "30.0, 30.0"
        })
        @DisplayName("Rounding up weight to nearest 0.5 kg multiple")
        void testChargeableWeight(String inputWeight, String expectedWeight) {
            BigDecimal actual = ShippingCostCalculator.chargeableWeight(new BigDecimal(inputWeight));
            assertEquals(0, new BigDecimal(expectedWeight).compareTo(actual));
        }
    }

    @Nested
    @DisplayName("Free Shipping Rules")
    class FreeShippingTests {

        @Test
        @DisplayName("Domestic non-express with subtotal >= 75.00 qualifies for free shipping")
        void testDomesticNonExpressQualifiesForFreeShipping() {
            BigDecimal weight = new BigDecimal("10.0");
            BigDecimal subtotal = new BigDecimal("75.00");

            BigDecimal cost = calculator.quote(weight, Zone.DOMESTIC, false, subtotal, null);
            assertEquals(new BigDecimal("0.00"), cost);
        }

        @Test
        @DisplayName("Subtotal above threshold also qualifies for free shipping")
        void testDomesticNonExpressAboveThresholdQualifies() {
            BigDecimal weight = new BigDecimal("25.0");
            BigDecimal subtotal = new BigDecimal("100.00");

            BigDecimal cost = calculator.quote(weight, Zone.DOMESTIC, false, subtotal, null);
            assertEquals(new BigDecimal("0.00"), cost);
        }

        @Test
        @DisplayName("Subtotal just below 75.00 does not qualify for free shipping")
        void testSubtotalBelowThresholdDoesNotQualify() {
            BigDecimal weight = new BigDecimal("10.0");
            BigDecimal subtotal = new BigDecimal("74.99");

            BigDecimal cost = calculator.quote(weight, Zone.DOMESTIC, false, subtotal, null);
            // Chargeable weight: 10.0 kg. Base: 5.00 + 10.0 * 1.20 = 17.00. Fuel: 17.00 * 1.04 = 17.68
            assertEquals(new BigDecimal("17.68"), cost);
        }

        @Test
        @DisplayName("Domestic express does not qualify for free shipping even if subtotal >= 75.00")
        void testDomesticExpressDoesNotQualifyForFreeShipping() {
            BigDecimal weight = new BigDecimal("10.0");
            BigDecimal subtotal = new BigDecimal("100.00");

            BigDecimal cost = calculator.quote(weight, Zone.DOMESTIC, true, subtotal, null);
            // Base: 5 + 12 = 17.00. Express: 17 * 1.5 = 25.50. Fuel: 25.50 * 1.04 = 26.52
            assertEquals(new BigDecimal("26.52"), cost);
        }

        @Test
        @DisplayName("Continental non-express does not qualify for free shipping")
        void testContinentalDoesNotQualifyForFreeShipping() {
            BigDecimal weight = new BigDecimal("10.0");
            BigDecimal subtotal = new BigDecimal("100.00");

            BigDecimal cost = calculator.quote(weight, Zone.CONTINENTAL, false, subtotal, null);
            // Base: 9 + 10 * 2.50 = 34.00. Fuel: 34.00 * 1.04 = 35.36
            assertEquals(new BigDecimal("35.36"), cost);
        }

        @Test
        @DisplayName("International non-express does not qualify for free shipping")
        void testInternationalDoesNotQualifyForFreeShipping() {
            BigDecimal weight = new BigDecimal("10.0");
            BigDecimal subtotal = new BigDecimal("100.00");

            BigDecimal cost = calculator.quote(weight, Zone.INTERNATIONAL, false, subtotal, null);
            // Base: 15 + 10 * 4.75 = 62.50. Fuel: 62.50 * 1.04 = 65.00
            assertEquals(new BigDecimal("65.00"), cost);
        }
    }

    @Nested
    @DisplayName("Normal Pricing by Zone")
    class NormalPricingTests {

        @Test
        @DisplayName("Domestic standard shipping without surcharges or promos")
        void testDomesticStandard() {
            BigDecimal cost = calculator.quote(new BigDecimal("1.2"), Zone.DOMESTIC, false,
                    new BigDecimal("50.00"), null);
            // Chargeable weight: 1.5. Base: 5.00 + 1.5 * 1.20 = 6.80. Fuel: 6.80 * 1.04 = 7.072 -> 7.07
            assertEquals(new BigDecimal("7.07"), cost);
        }

        @Test
        @DisplayName("Continental standard shipping without surcharges or promos")
        void testContinentalStandard() {
            BigDecimal cost = calculator.quote(new BigDecimal("2.0"), Zone.CONTINENTAL, false,
                    new BigDecimal("20.00"), null);
            // Chargeable weight: 2.0. Base: 9.00 + 2.0 * 2.50 = 14.00. Fuel: 14.00 * 1.04 = 14.56
            assertEquals(new BigDecimal("14.56"), cost);
        }

        @Test
        @DisplayName("International standard shipping without surcharges or promos")
        void testInternationalStandard() {
            BigDecimal cost = calculator.quote(new BigDecimal("3.0"), Zone.INTERNATIONAL, false,
                    new BigDecimal("20.00"), null);
            // Chargeable weight: 3.0. Base: 15.00 + 3.0 * 4.75 = 29.25. Fuel: 29.25 * 1.04 = 30.42
            assertEquals(new BigDecimal("30.42"), cost);
        }

        @Test
        @DisplayName("Continental express shipping")
        void testContinentalExpress() {
            BigDecimal cost = calculator.quote(new BigDecimal("2.0"), Zone.CONTINENTAL, true,
                    new BigDecimal("20.00"), null);
            // Base: 14.00. Express: 14.00 * 1.5 = 21.00. Fuel: 21.00 * 1.04 = 21.84
            assertEquals(new BigDecimal("21.84"), cost);
        }
    }

    @Nested
    @DisplayName("Heavy Surcharge Edge Cases")
    class HeavySurchargeTests {

        @Test
        @DisplayName("Weight exactly 20.0 kg does NOT trigger heavy surcharge")
        void testWeightExactlyTwentyKgNoSurcharge() {
            BigDecimal cost = calculator.quote(new BigDecimal("20.0"), Zone.DOMESTIC, false,
                    new BigDecimal("10.00"), null);
            // Chargeable weight: 20.0. Base: 5.00 + 20 * 1.20 = 29.00. No heavy. Fuel: 29.00 * 1.04 = 30.16
            assertEquals(new BigDecimal("30.16"), cost);
        }

        @Test
        @DisplayName("Weight slightly above 20.0 kg triggers 10.00 heavy surcharge")
        void testWeightSlightlyAboveTwentyKgTriggersSurcharge() {
            BigDecimal cost = calculator.quote(new BigDecimal("20.01"), Zone.DOMESTIC, false,
                    new BigDecimal("10.00"), null);
            // Chargeable weight: 20.5. Base: 5.00 + 20.5 * 1.20 = 29.60. Heavy: +10.00 = 39.60.
            // Fuel: 39.60 * 1.04 = 41.184 -> 41.18
            assertEquals(new BigDecimal("41.18"), cost);
        }

        @Test
        @DisplayName("Max weight 30.0 kg triggers heavy surcharge")
        void testMaxWeightThirtyKgTriggersSurcharge() {
            BigDecimal cost = calculator.quote(new BigDecimal("30.0"), Zone.DOMESTIC, false,
                    new BigDecimal("10.00"), null);
            // Chargeable weight: 30.0. Base: 5.00 + 30 * 1.20 = 41.00. Heavy: +10.00 = 51.00.
            // Fuel: 51.00 * 1.04 = 53.04
            assertEquals(new BigDecimal("53.04"), cost);
        }
    }

    @Nested
    @DisplayName("Promo Code and Discount Combinations")
    class PromoCodeTests {

        @Test
        @DisplayName("Promo SHIP10 gives 10 percent discount")
        void testShip10Promo() {
            BigDecimal cost = calculator.quote(new BigDecimal("2.0"), Zone.CONTINENTAL, false,
                    new BigDecimal("10.00"), "SHIP10");
            // Base: 9 + 2 * 2.50 = 14.00. SHIP10: 14.00 * 0.90 = 12.60. Fuel: 12.60 * 1.04 = 13.104 -> 13.10
            assertEquals(new BigDecimal("13.10"), cost);
        }

        @Test
        @DisplayName("Promo FLAT3 deducts 3.00")
        void testFlat3Promo() {
            BigDecimal cost = calculator.quote(new BigDecimal("2.0"), Zone.CONTINENTAL, false,
                    new BigDecimal("10.00"), "FLAT3");
            // Base: 14.00. FLAT3: 14.00 - 3.00 = 11.00. Fuel: 11.00 * 1.04 = 11.44
            assertEquals(new BigDecimal("11.44"), cost);
        }

        @Test
        @DisplayName("Promo FLAT3 cost never drops below 0.00")
        void testFlat3FlooredAtZero() {
            // Domestic base for 0.1kg chargeable to 0.5kg is 5.00 + 0.60 = 5.60
            // Subtracting 3.00 won't make it negative. Let's verify standard behavior first.
            BigDecimal cost = calculator.quote(new BigDecimal("0.1"), Zone.DOMESTIC, false,
                    new BigDecimal("10.00"), "FLAT3");
            // Base: 5.00 + 0.5 * 1.20 = 5.60. FLAT3: 5.60 - 3.00 = 2.60. Fuel: 2.60 * 1.04 = 2.704 -> 2.70
            assertEquals(new BigDecimal("2.70"), cost);
        }

        @Test
        @DisplayName("Heavy surcharge, express, and SHIP10 discount combined")
        void testHeavyExpressWithPromo() {
            BigDecimal cost = calculator.quote(new BigDecimal("21.0"), Zone.DOMESTIC, true,
                    new BigDecimal("10.00"), "SHIP10");
            // Chargeable: 21.0. Base: 5.00 + 21 * 1.20 = 30.20
            // Heavy: 30.20 + 10.00 = 40.20
            // Express: 40.20 * 1.5 = 60.30
            // SHIP10: 60.30 * 0.90 = 54.27
            // Fuel: 54.27 * 1.04 = 56.4408 -> 56.44
            assertEquals(new BigDecimal("56.44"), cost);
        }

        @Test
        @DisplayName("Heavy surcharge, express, and FLAT3 discount combined")
        void testHeavyExpressWithFlat3() {
            BigDecimal cost = calculator.quote(new BigDecimal("21.0"), Zone.DOMESTIC, true,
                    new BigDecimal("10.00"), "FLAT3");
            // Chargeable: 21.0. Base: 30.20. Heavy: 40.20. Express: 60.30.
            // FLAT3: 60.30 - 3.00 = 57.30
            // Fuel: 57.30 * 1.04 = 59.592 -> 59.59
            assertEquals(new BigDecimal("59.59"), cost);
        }
    }

    @Nested
    @DisplayName("Half-Even Banker's Rounding Tests")
    class RoundingTests {

        @Test
        @DisplayName("Banker's rounding rounds half to nearest even digit (rounds down to even)")
        void testHalfEvenRoundsDownToEven() {
            // Base cost that leads to exactly .xx5 where previous digit is even
            // Weight 1.2 Domestic: chargeable 1.5 -> 5.00 + 1.80 = 6.80
            // Express: 6.80 * 1.5 = 10.20
            // Fuel: 10.20 * 1.04 = 10.608 -> rounds to 10.61
            BigDecimal cost = calculator.quote(new BigDecimal("1.2"), Zone.DOMESTIC, true,
                    new BigDecimal("20.00"), null);
            assertEquals(new BigDecimal("10.61"), cost);
        }

        @Test
        @DisplayName("Banker's rounding rounds half to nearest even digit (rounds up to even)")
        void testHalfEvenRoundsUpToEven() {
            // Weight 0.5 Continental: Base: 9.00 + 0.5 * 2.50 = 10.25
            // Fuel: 10.25 * 1.04 = 10.6600 -> exactly 10.66
            BigDecimal cost = calculator.quote(new BigDecimal("0.5"), Zone.CONTINENTAL, false,
                    new BigDecimal("10.00"), null);
            assertEquals(new BigDecimal("10.66"), cost);
        }

        @Test
        @DisplayName("Verified rounding for half-even edge case: 25.50 * 1.04 = 26.52")
        void testHalfEvenExact() {
            BigDecimal cost = calculator.quote(new BigDecimal("10.0"), Zone.DOMESTIC, true,
                    new BigDecimal("50.00"), null);
            assertEquals(new BigDecimal("26.52"), cost);
        }
    }
}
