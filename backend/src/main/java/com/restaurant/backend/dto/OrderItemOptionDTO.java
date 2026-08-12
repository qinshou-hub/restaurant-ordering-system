package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class OrderItemOptionDTO {
    private Long groupId;
    private Long optionId;
    private Long selectedDishId;
    private String groupName;
    private String selectedDishName;
    private Double additionalPrice;
    private Integer sortOrder;
    private Integer quantity;
}
