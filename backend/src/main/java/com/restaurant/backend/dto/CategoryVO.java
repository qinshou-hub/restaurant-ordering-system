package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class CategoryVO {

    private Long id;

    private String name;

    /**
     * 0 = 停用
     * 1 = 启用
     */
    private Integer status;

    private String statusName;

    private Integer sortOrder;

}
