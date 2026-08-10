package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class RestaurantConfigDTO {

    /**
     * 订单模式：
     *
     * 0 = 仅桌号点餐
     * 1 = 仅到店取餐
     * 2 = 两种都支持
     */
    private Integer orderMode;

}