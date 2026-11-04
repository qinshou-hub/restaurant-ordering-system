package com.restaurant.backend.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class Category extends com.restaurant.backend.restaurant.RestaurantOwned {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  private String name;

  private Integer status;

  /** 商家配置的展示顺序，数值越小越靠前。 */
  @Column(name = "sort_order", nullable = false)
  private Integer sortOrder = 0;
}
