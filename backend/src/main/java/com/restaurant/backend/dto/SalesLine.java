package com.restaurant.backend.dto;

import java.time.LocalDateTime;

/** 统计仅投影必要字段，不读取用户、备注、图片或套餐内部选项。 */
public record SalesLine(
    Long orderId,
    LocalDateTime createdAt,
    Long dishId,
    String dishName,
    Integer quantity,
    Double price,
    Long categoryIdSnapshot,
    String categoryNameSnapshot,
    Long currentCategoryId,
    String currentCategoryName) {}
