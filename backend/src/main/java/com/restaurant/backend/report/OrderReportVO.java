package com.restaurant.backend.report;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 经营查询专用只读快照，不返回用户、openid、手机号或订单备注。 */
public record OrderReportVO(
    Long id,
    LocalDateTime createTime,
    Integer status,
    String statusName,
    BigDecimal totalPrice,
    Integer orderType,
    String orderTypeName,
    String code,
    List<Item> items) {
  public record Item(
      Long id,
      String dishName,
      BigDecimal price,
      Integer quantity,
      BigDecimal subtotal,
      String selections) {}
}
