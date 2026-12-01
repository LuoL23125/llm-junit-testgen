package edu.neu.testgen;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import edu.neu.testgen.ShippingCostCalculator.Zone;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

class ShippingCostCalculatorTest {

    private ShippingCostCalculator calculator;

    @BeforeEach
    void setUp() {
        calculator = new ShippingCostCalculator();
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @Nested
    @DisplayName("Normal quote calculation")
    class NormalBehavior {

        @ParameterizedTest(name = "{0} kg, {1}, express={2}, subtotal={3}, promo={4} -> {5}")
        @CsvSource(nullValues = "NONE", value = {
                // basic zone pricing
                "1.0,   DOMESTIC,      false, 0.00,  NONE,   6.45",
                "1.2,   DOMESTIC,      false, 0,     NONE,   7.07",
                "0.1,   DOMESTIC,      false, 0,     NONE,   5.82",
                "2.0,   CONTINENTAL,   false, 0,     NONE,   14.56",
                "3.0,   INTERNATIONAL, false, 0,     NONE,   30.42",
                // express
                "1.0,   DOMESTIC,      true,  0,     NONE,   9.67",
                "2.0,   CONTINENTAL,   true,  0,     NONE,   21.84",
                // promo codes
                "2.0,   CONTINENTAL,   false, 0,     SHIP10, 13.10",
                "2.0,   CONTINENTAL,   false, 0,     FLAT3,  11.44",
                "0.1,   DOMESTIC,      false, 0,     FLAT3,  2.70",
                "2.0,   CONTINENTAL,   true,  0,     FLAT3,  18.72",
                // FLAT3 applied after express (order matters)
                "1.0,   DOMESTIC,      true,  0,     FLAT3,  6.55",
                // heavy surcharge boundary
                "20,    DOMESTIC,      false, 0,     NONE,   30.16",
                "20.01, DOMESTIC,      false, 0,     NONE,   41.18",
                "30,    DOMESTIC,      false, 0,     NONE,   53.04",
                "30,    CONTINENTAL,   false, 0,     NONE,   97.76",
                "30,    INTERNATIONAL, false, 0,     SHIP10, 156.78",
                // everything combined
                "25,    DOMESTIC,      true,  0,     SHIP10, 63.18"
        })
        void quoteMatchesSpecification(BigDecimal weight, Zone zone, boolean express,
                                       BigDecimal subtotal, String promo, BigDecimal expected) {
            BigDecimal result = calculator.quote(weight, zone, express, subtotal, promo);
            assertEquals(expected, result);
            assertEquals(2, result.scale());
        }

        @Test
        void nullPromoCodeMeansNoCode() {
            BigDecimal withNull = calculator.quote(bd("2.0"), Zone.CONTINENTAL, false, bd("10"), null);
            assertEquals(bd("14.56"), withNull);
        }

        @Test
        void zeroSubtotalIsAccepted() {
            assertEquals(bd("6.45"), calculator.quote(bd("1.0"), Zone.DOMESTIC, false, BigDecimal.ZERO, null));
        }

        @Test
        void maximumWeightIsAccepted() {
            assertDoesNotThrow(() -> calculator.quote(bd("30"), Zone.INTERNATIONAL, false, bd("0"), null));
        }

        @Test
        void tinyWeightIsChargedAsHalfKilo() {
            BigDecimal tiny = calculator.quote(bd("0.0001"), Zone.DOMESTIC, false, bd("0"), null);
            BigDecimal half = calculator.quote(bd("0.5"), Zone.DOMESTIC, false, bd("0"), null);
            assertEquals(half, tiny);
            assertEquals(bd("5.82"), tiny);
        }

        @Test
        void weightJustAboveHalfKiloBoundaryRoundsUp() {
            assertEquals(bd("6.45"),
                    calculator.quote(bd("0.5000001"), Zone.DOMESTIC, false, bd("0"), null));
        }
    }

    @Nested
    @DisplayName("Banker's rounding (HALF_EVEN)")
    class Rounding {

        @Test
        void halfRoundsDownToEvenDigit() {
            // INTERNATIONAL 7.5 kg: (15 + 35.625) * 0.90 * 1.04 = 47.385 -> 47.38
            assertEquals(bd("47.38"),
                    calculator.quote(bd("7.5"), Zone.INTERNATIONAL, false, bd("0"), "SHIP10"));
        }

        @Test
        void halfRoundsUpToEvenDigit() {
            // INTERNATIONAL 2.5 kg: (15 + 11.875) * 0.90 * 1.04 = 25.155 -> 25.16
            assertEquals(bd("25.16"),
                    calculator.quote(bd("2.5"), Zone.INTERNATIONAL, false, bd("0"), "SHIP10"));
        }

        @Test
        void resultWithExactTwoDecimalsKeepsScaleTwo() {
            BigDecimal result = calculator.quote(bd("3.0"), Zone.INTERNATIONAL, false, bd("0"), null);
            assertEquals(bd("30.42"), result);
            assertEquals(2, result.scale());
        }
    }

    @Nested
    @DisplayName("Free shipping")
    class FreeShipping {

        @ParameterizedTest
        @ValueSource(strings = {"75.00", "75", "75.001", "1000"})
        void domesticNonExpressAtOrAboveThresholdIsFree(String subtotal) {
            BigDecimal result = calculator.quote(bd("1.0"), Zone.DOMESTIC, false, bd(subtotal), null);
            assertEquals(bd("0.00"), result);
            assertEquals(2, result.scale());
        }

        @ParameterizedTest
        @ValueSource(strings = {"SHIP10", "FLAT3"})
        void promoCodeIsNotAppliedToFreeShipping(String promo) {
            assertEquals(bd("0.00"), calculator.quote(bd("5"), Zone.DOMESTIC, false, bd("80"), promo));
        }

        @Test
        void heavyParcelIsStillFree() {
            assertEquals(bd("0.00"), calculator.quote(bd("30"), Zone.DOMESTIC, false, bd("500"), null));
        }

        @Test
        void justBelowThresholdIsCharged() {
            assertEquals(bd("6.45"), calculator.quote(bd("1.0"), Zone.DOMESTIC, false, bd("74.99"), null));
        }

        @Test
        void expressDomesticIsNeverFree() {
            assertEquals(bd("9.67"), calculator.quote(bd("1.0"), Zone.DOMESTIC, true, bd("75.00"), null));
        }

        @Test
        void continentalIsNeverFree() {
            assertEquals(bd("14.56"), calculator.quote(bd("2.0"), Zone.CONTINENTAL, false, bd("75.00"), null));
        }

        @Test
        void internationalIsNeverFree() {
            assertEquals(bd("30.42"), calculator.quote(bd("3.0"), Zone.INTERNATIONAL, false, bd("1000"), null));
        }
    }

    @Nested
    @DisplayName("Chargeable weight")
    class ChargeableWeight {

        @ParameterizedTest(name = "{0} kg -> {1} kg")
        @CsvSource({
                "1.2,       1.5",
                "1.5,       1.5",
                "0.1,       0.5",
                "1.0,       1.0",
                "1.51,      2.0",
                "0.5000001, 1.0",
                "20.01,     20.5",
                "30,        30"
        })
        void roundsUpToNextHalfKilo(BigDecimal weight, BigDecimal expected) {
            BigDecimal actual = ShippingCostCalculator.chargeableWeight(weight);
            assertEquals(0, expected.compareTo(actual), "expected " + expected + " but was " + actual);
        }
    }

    @Nested
    @DisplayName("Validation and error handling")
    class Validation {

        @ParameterizedTest
        @ValueSource(strings = {"0", "0.00", "-0.1", "-1", "30.01", "30.0000001", "31", "100"})
        void invalidWeightThrows(String weight) {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd(weight), Zone.DOMESTIC, false, bd("10"), null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"-0.01", "-1", "-100"})
        void negativeSubtotalThrows(String subtotal) {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("1.0"), Zone.DOMESTIC, false, bd(subtotal), null));
        }

        @Test
        void internationalExpressIsUnsupported() {
            assertThrows(UnsupportedOperationException.class,
                    () -> calculator.quote(bd("1.0"), Zone.INTERNATIONAL, true, bd("10"), null));
        }

        @Test
        void internationalExpressIsUnsupportedEvenWithValidPromoAndHighSubtotal() {
            assertThrows(UnsupportedOperationException.class,
                    () -> calculator.quote(bd("1.0"), Zone.INTERNATIONAL, true, bd("1000"), "SHIP10"));
        }

        @ParameterizedTest
        @ValueSource(strings = {"ship10", "Ship10", "flat3", "Flat3", "SHIP 10", " SHIP10", "SHIP10 ", "", "FREE"})
        void unknownOrWrongCasePromoCodeThrows(String promo) {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("1.0"), Zone.CONTINENTAL, false, bd("10"), promo));
        }

        @Test
        void unknownPromoCodeThrowsEvenWhenShippingWouldBeFree() {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("1.0"), Zone.DOMESTIC, false, bd("100"), "BOGUS"));
        }

        @Test
        void weightIsValidatedBeforeInternationalExpress() {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("0"), Zone.INTERNATIONAL, true, bd("10"), null));
        }

        @Test
        void subtotalIsValidatedBeforeInternationalExpress() {
            assertThrows(IllegalArgumentException.class,
                    () -> calculator.quote(bd("1"), Zone.INTERNATIONAL, true, bd("-1"), null));
        }

        @Test
        void internationalExpressIsCheckedBeforePromoCode() {
            assertThrows(UnsupportedOperationException.class,
                    () -> calculator.quote(bd("1"), Zone.INTERNATIONAL, true, bd("10"), "BOGUS"));
        }

        @Test
        void nullWeightThrowsNpe() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(null, Zone.DOMESTIC, false, bd("10"), null));
            assertEquals("weightKg", ex.getMessage());
        }

        @Test
        void nullZoneThrowsNpe() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(bd("1"), null, false, bd("10"), null));
            assertEquals("zone", ex.getMessage());
        }

        @Test
        void nullSubtotalThrowsNpe() {
            NullPointerException ex = assertThrows(NullPointerException.class,
                    () -> calculator.quote(bd("1"), Zone.DOMESTIC, false, null, null));
            assertEquals("orderSubtotal", ex.getMessage());
        }

        @Test
        void nullCheckHappensBeforeRangeValidation() {
            assertThrows(NullPointerException.class,
                    () -> calculator.quote(bd("-5"), Zone.DOMESTIC, false, null, "BOGUS"));
        }

        @ParameterizedTest
        @EnumSource(value = Zone.class, names = {"DOMESTIC", "CONTINENTAL"})
        void expressIsSupportedOutsideInternational(Zone zone) {
            BigDecimal result = assertDoesNotThrow(
                    () -> calculator.quote(bd("1.0"), zone, true, bd("0"), null));
            assertTrue(result.signum() > 0);
            assertEquals(2, result.scale());
        }
    }
}
