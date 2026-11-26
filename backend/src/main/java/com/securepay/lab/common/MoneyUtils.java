package com.securepay.lab.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Exact decimal monetary arithmetic helper.
 * Prohibits floating-point math for INR and GST calculations.
 */
public final class MoneyUtils {
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private MoneyUtils() {}

    public static BigDecimal scale(BigDecimal amount) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    public static BigDecimal subtotal(BigDecimal unitPrice, int quantity) {
        return scale(unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    public static BigDecimal gstAmount(BigDecimal subtotal, BigDecimal gstPercentage) {
        return subtotal.multiply(gstPercentage)
                .divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal total(BigDecimal subtotal, BigDecimal gst) {
        return scale(subtotal.add(gst));
    }
}
