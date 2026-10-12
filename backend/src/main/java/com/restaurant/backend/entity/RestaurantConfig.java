package com.restaurant.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Getter
@Setter
@Table(name = "restaurant_config")
public class RestaurantConfig {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /**
   * 订单模式
   *
   * <p>0 桌号 1 取餐号 2 两者都支持
   */
  private Integer orderMode;
}
