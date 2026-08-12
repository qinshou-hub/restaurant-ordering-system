package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class ManagerDishDetailVO {

    private String dishType;

    private Boolean packageDish;

    private Long id;

    private String name;

    private Double price;

    private String description;

    private String detailDescription;

    private String imageUrl;

    private Integer status;

    private String statusName;

    private Long categoryId;

    private String categoryName;

    private Integer categoryStatus;

    private String categoryStatusName;

    private Boolean customerVisible;

    private List<DishImageVO> images;

}
