package com.restaurant.backend.dining;

import jakarta.persistence.*;
import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Embeddable
@Getter
@Setter
public class DiningOption {
  @Column(name = "group_id")
  private Long groupId;

  @Column(name = "dish_id")
  private Long dishId;

  @Column(name = "group_name", length = 100)
  private String groupName;

  @Column(name = "dish_name", length = 255)
  private String dishName;

  @Column(name = "additional_price", precision = 14, scale = 2)
  private BigDecimal additionalPrice;

  private Integer quantity;
}
