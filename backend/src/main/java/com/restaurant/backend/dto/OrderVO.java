package com.restaurant.backend.dto;


import lombok.Data;
import java.time.LocalDateTime;
import java.util.List;


@Data
public class OrderVO {

    //订单id
    private Long id;

    //订单总价
    private Double totalPrice;

    //订单状态
    private Integer status;

    //状态名称
    private String statusName;

    //订单创建时间
    private LocalDateTime createTime;

    private List<OrderItemDTO> items;

    //订单备注
    private String remark;

    //订单类型
    private Integer orderType;

    //桌号型/订单号型
    private String orderCode;

    //订单类型名称
    private String orderTypeName;

    /**
     * 关联餐桌ID。
     */
    private Long tableId;

    /**
     * 下单时的餐桌编号。
     */
    private String tableCode;

    /**
     * 餐桌显示名称。
     */
    private String tableName;
}
