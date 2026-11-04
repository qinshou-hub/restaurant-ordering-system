package com.restaurant.backend.restaurant;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@MappedSuperclass
@Getter
@Setter
public abstract class RestaurantOwned {
  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private Long restaurantId;

  @PrePersist
  public void assignRestaurant() {
    long current = RestaurantContext.requireId();
    if (restaurantId != null && restaurantId != current)
      throw new com.restaurant.backend.exception.BusinessException("不能跨餐厅写入数据");
    restaurantId = current;
  }

  @PreUpdate
  @PreRemove
  public void checkRestaurant() {
    if (!java.util.Objects.equals(restaurantId, RestaurantContext.current()))
      throw new com.restaurant.backend.exception.BusinessException("不能跨餐厅修改数据");
  }
}
