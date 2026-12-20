package com.inventory.catalog.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cost of one base unit in KGS. Shipping is mass (kg) x the cargo company's price per kg x the exchange rate
 * of the currency that price is quoted in. Each part is rounded to tyiyn, so the parts always add up to the total.
 */
public record LandedCost(BigDecimal originalKgs, BigDecimal shippingKgs, BigDecimal totalKgs) {

    public static LandedCost of(BigDecimal originalAmount, BigDecimal originalRate,
                                BigDecimal massKg, BigDecimal freightCoefficient, BigDecimal freightRate) {
        var original = toTyiyn(originalAmount.multiply(originalRate));
        var shipping = toTyiyn(massKg.multiply(freightCoefficient).multiply(freightRate));
        return new LandedCost(original, shipping, original.add(shipping));
    }

    private static BigDecimal toTyiyn(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }
}
