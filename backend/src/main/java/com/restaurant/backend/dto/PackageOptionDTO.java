package com.restaurant.backend.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PackageOptionDTO {
    private Long id;
    private Long dishId;
    private String dishName;
    private String imageUrl;
    private BigDecimal additionalPrice;
    private Integer sortOrder;
    private Integer status;
}
