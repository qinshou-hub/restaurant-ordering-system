package com.restaurant.backend.entity;


import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;


@Data
@Entity
@Table(
        name = "orders",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_orders_user_client_request",
                columnNames = {"user_id", "client_request_id"}
        )
)
public class Orders {



    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "client_request_id", length = 64)
    private String clientRequestId;


    //订单总金额
    private Double totalPrice;


    //订单状态
    /*
       0 待支付
       1 已支付
       2 制作中
       3 已完成
       4 已取消
    */
    private Integer status;

    private String remark;

    //创建时间
    private LocalDateTime createTime;


    //一个订单包含多个订单详情
    @OneToMany(
            mappedBy = "orders",
            cascade = CascadeType.ALL,
            orphanRemoval = true
    )
    private List<OrderItem> items;

    // 保存订单之前自动设置创建时间
    @PrePersist
    public void beforeCreate(){

        this.createTime = LocalDateTime.now();

    }

    /**
     * 订单标识类型
     * 0 桌号
     * 1 取餐号
     */
    private Integer orderType;


    /**
     * 桌号或者取餐号
     */
    private String orderCode;

    /**
     * 堂食订单关联的真实餐桌。
     *
     * 历史订单可能没有table_id，
     * 因此当前不设置nullable=false。
     */
    @ManyToOne
    @JoinColumn(name = "table_id")
    private RestaurantTable restaurantTable;

    /**
     * 下单时的餐桌编号快照。
     *
     * 即使商家以后修改餐桌编号，
     * 历史订单仍然保留下单时的编号。
     */
    @Column(
            name = "table_code",
            length = 30
    )
    private String tableCode;

    //所属用户
    @ManyToOne
    @JoinColumn(name="user_id")
    private User user;

}
