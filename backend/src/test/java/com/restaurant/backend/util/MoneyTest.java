package com.restaurant.backend.util;

import static org.junit.jupiter.api.Assertions.*;

import com.restaurant.backend.exception.BusinessException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyTest {
  @Test
  void rejectsNonFiniteAndInvalidPrices() {
    for (double value :
        new double[] {Double.NaN, Double.POSITIVE_INFINITY, -1, 0, 1.001, 100000000}) {
      assertThrows(BusinessException.class, () -> Money.positivePrice(value));
    }
  }

  @Test
  void decimalArithmeticRemainsExact() {
    assertEquals(
        0,
        new BigDecimal("0.30").compareTo(Money.positivePrice(0.1).multiply(new BigDecimal("3"))));
  }
}
