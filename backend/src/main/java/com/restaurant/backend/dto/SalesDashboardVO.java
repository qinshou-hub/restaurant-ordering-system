package com.restaurant.backend.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 金额使用订单明细的成交单价，份数按购买条目统计，套餐不再拆分重复计数。 */
public record SalesDashboardVO(
    int days,
    LocalDateTime from,
    LocalDateTime to,
    int orderCount,
    long quantity,
    BigDecimal salesAmount,
    long legacyItemCount,
    List<SalesRow> dishes,
    List<SalesRow> categories) {
  public record SalesRow(Long id, String name, long quantity, BigDecimal salesAmount) {}
}
