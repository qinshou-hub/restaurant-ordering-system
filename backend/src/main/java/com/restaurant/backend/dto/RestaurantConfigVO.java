package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class RestaurantConfigVO {

    private Long id;

    /**
     * 0 = 仅桌号点餐
     * 1 = 仅到店取餐
     * 2 = 两种都支持
     */
    private Integer orderMode;

    /**
     * 用餐模式中文名称。
     */
    private String orderModeName;

    /**
     * 当前是否支持桌号点餐。
     */
    private Boolean tableOrderSupported;

    /**
     * 当前是否支持到店取餐。
     */
    private Boolean pickupOrderSupported;

}