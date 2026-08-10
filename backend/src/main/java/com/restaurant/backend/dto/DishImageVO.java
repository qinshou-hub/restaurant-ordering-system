package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class DishImageVO {

    private Long id;

    private String imageUrl;

    private Integer sortOrder;

    private Boolean cover;

}
