package com.restaurant.backend.dining;

import com.restaurant.backend.restaurant.RestaurantOwned;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

/** 一次完整用餐；不复用旧订单的支付/制作状态。 */
@Entity
@Table(
    name = "dining_bill",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uk_dining_open_request",
          columnNames = {"restaurant_id", "opened_by", "open_request_id"}),
      @UniqueConstraint(
          name = "uk_dining_join_code",
          columnNames = {"restaurant_id", "table_id", "join_code"})
    })
@Getter
@Setter
public class DiningBill extends RestaurantOwned {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "table_id", nullable = false)
  private Long tableId;

  @Column(name = "table_code", nullable = false, length = 30)
  private String tableCode;

  @Column(nullable = false, length = 20)
  private String state = "OPEN";

  @Column(name = "join_code", nullable = false, length = 16)
  private String joinCode;

  @Column(name = "open_request_id", nullable = false, length = 64)
  private String openRequestId;

  @Column(name = "opened_by", nullable = false)
  private Long openedBy;

  @Column(name = "opened_at", nullable = false)
  private LocalDateTime openedAt = LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"));

  @Column(name = "settled_at")
  private LocalDateTime settledAt;

  @Column(name = "closed_at")
  private LocalDateTime closedAt;

  @Column(name = "paid_amount", nullable = false, precision = 14, scale = 2)
  private BigDecimal paidAmount = BigDecimal.ZERO;

  @Column(name = "payment_method", length = 30)
  private String paymentMethod;

  @Column(name = "receipt_request_id", length = 64)
  private String receiptRequestId;
}
