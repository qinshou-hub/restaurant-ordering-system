package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class RestaurantTableDTO {

    /**
     * 餐桌编号。
     */
    private String tableCode;

    /**
     * 餐桌显示名称。
     */
    private String tableName;

}