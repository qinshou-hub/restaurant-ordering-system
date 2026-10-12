package com.restaurant.backend.util;

import com.restaurant.backend.exception.BusinessException;
import java.math.BigDecimal;

/** 在业务计算阶段使用十进制金额；保留现有接口和数据库字段，避免隐式迁移。 */
public final class Money {
  private static final BigDecimal MAX_PRICE = new BigDecimal("99999999.99");

  private Money() {}

  public static BigDecimal positivePrice(Double value) {
    if (value == null || !Double.isFinite(value) || value <= 0) {
      throw new BusinessException("菜品价格必须是有效的正数");
    }
    BigDecimal price = BigDecimal.valueOf(value);
    if (price.stripTrailingZeros().scale() > 2 || price.compareTo(MAX_PRICE) > 0) {
      throw new BusinessException("菜品价格最多两位小数，且不能超过99999999.99元");
    }
    return price;
  }
}
