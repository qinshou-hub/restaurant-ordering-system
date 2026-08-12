package com.restaurant.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@Entity
@Table(name = "order_item_option")
public class OrderItemOption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false)
    @JsonIgnore
    private OrderItem orderItem;

    @Column(name = "package_group_id")
    private Long packageGroupId;

    @Column(name = "selected_dish_id")
    private Long selectedDishId;

    @Column(name = "group_name", nullable = false, length = 100)
    private String groupName;

    @Column(name = "selected_dish_name", nullable = false, length = 255)
    private String selectedDishName;

    @Column(name = "additional_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal additionalPrice;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(nullable = false)
    private Integer quantity;

    @PrePersist
    public void beforeCreate() {
        if (quantity == null) {
            quantity = 1;
        }
    }
}
