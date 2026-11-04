package com.restaurant.backend.reorder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** 顾客私有购买历史，只含本人的商品记录，不含顾客凭据或他人订单。 */
public record BoughtVO(Preview latest, List<Dish> dishes) {
  public record Dish(
      Long id,
      String name,
      BigDecimal price,
      String imageUrl,
      String dishType,
      long boughtCount,
      boolean available,
      String reason) {}

  public record Preview(
      Long orderId,
      LocalDateTime createTime,
      BigDecimal historicalTotal,
      BigDecimal currentTotal,
      List<Line> items,
      List<String> differences,
      String sourceType) {
    public Preview(
        Long orderId,
        LocalDateTime createTime,
        BigDecimal historicalTotal,
        BigDecimal currentTotal,
        List<Line> items,
        List<String> differences) {
      this(orderId, createTime, historicalTotal, currentTotal, items, differences, "ORDER");
    }

    public Preview asDining() {
      return new Preview(
          orderId, createTime, historicalTotal, currentTotal, items, differences, "DINE_IN");
    }
  }

  public record Line(
      Long itemId,
      Long dishId,
      String historicalName,
      String name,
      String imageUrl,
      String dishType,
      Integer quantity,
      BigDecimal historicalPrice,
      BigDecimal price,
      boolean available,
      String reason,
      List<Selection> selections) {}

  public record Selection(
      Long groupId,
      String groupName,
      Long optionId,
      Long dishId,
      String dishName,
      String imageUrl,
      BigDecimal additionalPrice,
      Integer sortOrder,
      Integer quantity) {}
}
