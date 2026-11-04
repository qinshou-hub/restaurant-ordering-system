package com.restaurant.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
public class OrderItem {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // 所属订单
  @ManyToOne
  @JoinColumn(name = "order_id")
  @JsonIgnore
  private Orders orders;

  // 对应菜品
  @ManyToOne
  @JoinColumn(name = "dish_id")
  @JsonIgnore
  private Dish dish;

  // 下单时保存的菜名
  private String dishName;

  // 下单时的分类快照；旧订单为空，统计时明确标记使用当前分类。
  @Column(name = "category_id_snapshot")
  private Long categoryIdSnapshot;

  @Column(name = "category_name_snapshot")
  private String categoryNameSnapshot;

  // 下单时价格
  private Double price;

  // 数量
  private Integer quantity;

  @OneToMany(mappedBy = "orderItem", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<OrderItemOption> packageSelections;
}
