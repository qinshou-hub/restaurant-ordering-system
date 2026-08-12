package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class DishVO {

    private String dishType;

    private Boolean packageDish;

    private Long id;

    private String name;

    private Double price;

    private String description;

    private String imageUrl;

    /**
     * 菜品自身状态。
     *
     * 0 = 下架
     * 1 = 上架
     */
    private Integer status;

    private String statusName;

    /**
     * 所属分类。
     */
    private Long categoryId;

    private String categoryName;

    /**
     * 分类状态。
     *
     * 0 = 停用
     * 1 = 启用
     */
    private Integer categoryStatus;

    private String categoryStatusName;

    /**
     * 顾客当前是否真正可以看到该菜品。
     *
     * 菜品上架 + 分类启用
     * 才是true。
     */
    private Boolean customerVisible;

}
