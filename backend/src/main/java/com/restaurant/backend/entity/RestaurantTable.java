package com.restaurant.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
    name = "restaurant_table",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_restaurant_table_code",
          columnNames = {"restaurant_id", "table_code"})
    })
public class RestaurantTable extends com.restaurant.backend.restaurant.RestaurantOwned {
  @Column(name = "active_dining_bill_id")
  private Long activeDiningBillId;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /**
   * 餐桌编号。
   *
   * <p>例如： A01 A05 VIP01
   */
  @Column(name = "table_code", nullable = false, length = 30)
  private String tableCode;

  /**
   * 餐桌显示名称。
   *
   * <p>例如： 靠窗1号桌 大厅5号桌
   */
  @Column(name = "table_name", nullable = false, length = 50)
  private String tableName;

  /**
   * 餐桌状态。
   *
   * <p>0 = 停用 1 = 启用
   */
  @Column(nullable = false)
  private Integer status;

  /** 创建时间。 */
  @Column(name = "create_time", nullable = false)
  private LocalDateTime createTime;

  @PrePersist
  public void beforeCreate() {

    if (status == null) {

      status = 1;
    }

    if (createTime == null) {

      createTime = LocalDateTime.now();
    }
  }
}
