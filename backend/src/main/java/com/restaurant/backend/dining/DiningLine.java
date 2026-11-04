package com.restaurant.backend.dining;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "dining_line")
@Getter
@Setter
public class DiningLine {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "batch_id", nullable = false)
  private DiningBatch batch;

  @Column(name = "dish_id", nullable = false)
  private Long dishId;

  @Column(name = "dish_name", nullable = false, length = 255)
  private String dishName;

  @Column(name = "category_id")
  private Long categoryId;

  @Column(name = "category_name", length = 255)
  private String categoryName;

  @Column(name = "unit_price", nullable = false, precision = 14, scale = 2)
  private BigDecimal unitPrice;

  @Column(nullable = false)
  private Integer quantity;

  @Column(name = "returned_quantity", nullable = false)
  private Integer returnedQuantity = 0;

  @ElementCollection
  @CollectionTable(name = "dining_line_option", joinColumns = @JoinColumn(name = "line_id"))
  @OrderColumn(name = "option_position")
  private List<DiningOption> options = new ArrayList<>();

  public BigDecimal netTotal() {
    return unitPrice.multiply(BigDecimal.valueOf(quantity - returnedQuantity));
  }
}
