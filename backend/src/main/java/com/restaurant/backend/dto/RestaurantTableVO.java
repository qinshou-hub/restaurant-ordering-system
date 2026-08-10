package com.restaurant.backend.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class RestaurantTableVO {

    private Long id;

    private String tableCode;

    private String tableName;

    /**
     * 0 = 停用
     * 1 = 启用
     */
    private Integer status;

    private String statusName;

    private LocalDateTime createTime;

}