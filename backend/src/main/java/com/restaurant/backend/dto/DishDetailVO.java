package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class DishDetailVO {

    private String dishType;

    private Boolean packageDish;

    private Long id;

    private String name;

    private Double price;

    private String description;

    private String detailDescription;

    private Long categoryId;

    private String categoryName;

    /**
     * 兼容现有菜单和旧菜品数据的封面地址。
     */
    private String imageUrl;

    private List<DishImageVO> images;

}
