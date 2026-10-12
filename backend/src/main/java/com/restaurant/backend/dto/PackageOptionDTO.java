package com.restaurant.backend.dto;

import java.math.BigDecimal;
import lombok.Data;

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
