package edu.neu.testgen;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/**
 * Computes the shipping cost of one parcel.
 *
 * <h2>Calculation, in this exact order</h2>
 * <ol>
 *   <li><b>Validate.</b> {@code weightKg} must be {@code > 0} and {@code <= 30}, and
 *       {@code orderSubtotal} must be {@code >= 0}; otherwise {@link IllegalArgumentException}.
 *       {@code INTERNATIONAL} with {@code express} throws {@link UnsupportedOperationException}.
 *       An unknown promo code throws {@link IllegalArgumentException}; codes are
 *       <b>case-sensitive</b> and {@code null} means "no code".</li>
 *   <li><b>Free shipping.</b> A {@code DOMESTIC}, non-express parcel with
 *       {@code orderSubtotal >= 75.00} costs {@code 0.00}. Nothing else is applied
 *       (not even a promo code or the fuel surcharge).</li>
 *   <li><b>Chargeable weight.</b> The weight is rounded <b>up</b> to the next multiple of
 *       0.5 kg (1.2 → 1.5, 1.5 → 1.5, 0.1 → 0.5).</li>
 *   <li><b>Base cost</b> = zone base fee + chargeable weight × zone rate per kg:
 *     <table>
 *       <tr><th>Zone</th><th>Base fee</th><th>Per kg</th></tr>
 *       <tr><td>DOMESTIC</td><td>5.00</td><td>1.20</td></tr>
 *       <tr><td>CONTINENTAL</td><td>9.00</td><td>2.50</td></tr>
 *       <tr><td>INTERNATIONAL</td><td>15.00</td><td>4.75</td></tr>
 *     </table>
 *   </li>
 *   <li><b>Heavy surcharge.</b> Add 10.00 if the <i>actual</i> weight is strictly greater
 *       than 20 kg.</li>
 *   <li><b>Express.</b> Multiply by 1.5.</li>
 *   <li><b>Promo code.</b> {@code "SHIP10"}: 10% off. {@code "FLAT3"}: 3.00 off, but the
 *       cost never goes below 0.00.</li>
 *   <li><b>Fuel surcharge.</b> Multiply by 1.04.</li>
 *   <li><b>Round</b> once, at the end, to 2 decimal places with {@link RoundingMode#HALF_EVEN}
 *       (banker's rounding: 2.345 → 2.34, 2.355 → 2.36).</li>
 * </ol>
 * The result always has scale 2.
 */
public final class ShippingCostCalculator {

    public enum Zone { DOMESTIC, CONTINENTAL, INTERNATIONAL }

    static final BigDecimal MAX_WEIGHT_KG = new BigDecimal("30");
    static final BigDecimal HEAVY_THRESHOLD_KG = new BigDecimal("20");
    static final BigDecimal FREE_SHIPPING_THRESHOLD = new BigDecimal("75.00");

    private static final BigDecimal HALF_KG = new BigDecimal("0.5");
    private static final BigDecimal HEAVY_SURCHARGE = new BigDecimal("10.00");
    private static final BigDecimal EXPRESS_FACTOR = new BigDecimal("1.5");
    private static final BigDecimal SHIP10_FACTOR = new BigDecimal("0.90");
    private static final BigDecimal FLAT3_AMOUNT = new BigDecimal("3.00");
    private static final BigDecimal FUEL_FACTOR = new BigDecimal("1.04");

    /**
     * @throws NullPointerException if {@code weightKg}, {@code zone} or {@code orderSubtotal}
     *                              is null
     */
    public BigDecimal quote(BigDecimal weightKg, Zone zone, boolean express,
                            BigDecimal orderSubtotal, String promoCode) {
        Objects.requireNonNull(weightKg, "weightKg");
        Objects.requireNonNull(zone, "zone");
        Objects.requireNonNull(orderSubtotal, "orderSubtotal");
        if (weightKg.signum() <= 0 || weightKg.compareTo(MAX_WEIGHT_KG) > 0) {
            throw new IllegalArgumentException("weight must be in (0, 30] kg: " + weightKg);
        }
        if (orderSubtotal.signum() < 0) {
            throw new IllegalArgumentException("order subtotal must be >= 0: " + orderSubtotal);
        }
        if (zone == Zone.INTERNATIONAL && express) {
            throw new UnsupportedOperationException("express is not available internationally");
        }
        if (promoCode != null && !promoCode.equals("SHIP10") && !promoCode.equals("FLAT3")) {
            throw new IllegalArgumentException("unknown promo code: " + promoCode);
        }

        if (zone == Zone.DOMESTIC && !express
                && orderSubtotal.compareTo(FREE_SHIPPING_THRESHOLD) >= 0) {
            return BigDecimal.ZERO.setScale(2);
        }

        BigDecimal cost = baseFee(zone).add(chargeableWeight(weightKg).multiply(ratePerKg(zone)));
        if (weightKg.compareTo(HEAVY_THRESHOLD_KG) > 0) {
            cost = cost.add(HEAVY_SURCHARGE);
        }
        if (express) {
            cost = cost.multiply(EXPRESS_FACTOR);
        }
        if ("SHIP10".equals(promoCode)) {
            cost = cost.multiply(SHIP10_FACTOR);
        } else if ("FLAT3".equals(promoCode)) {
            cost = cost.subtract(FLAT3_AMOUNT).max(BigDecimal.ZERO);
        }
        cost = cost.multiply(FUEL_FACTOR);
        return cost.setScale(2, RoundingMode.HALF_EVEN);
    }

    /** Rounds {@code weightKg} up to the next multiple of 0.5 kg. */
    static BigDecimal chargeableWeight(BigDecimal weightKg) {
        BigDecimal halves = weightKg.divide(HALF_KG, 0, RoundingMode.CEILING);
        return halves.multiply(HALF_KG);
    }

    private static BigDecimal baseFee(Zone zone) {
        return switch (zone) {
            case DOMESTIC -> new BigDecimal("5.00");
            case CONTINENTAL -> new BigDecimal("9.00");
            case INTERNATIONAL -> new BigDecimal("15.00");
        };
    }

    private static BigDecimal ratePerKg(Zone zone) {
        return switch (zone) {
            case DOMESTIC -> new BigDecimal("1.20");
            case CONTINENTAL -> new BigDecimal("2.50");
            case INTERNATIONAL -> new BigDecimal("4.75");
        };
    }
}
