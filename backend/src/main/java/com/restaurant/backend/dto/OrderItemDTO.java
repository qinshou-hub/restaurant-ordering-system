package com.restaurant.backend.dto;


import lombok.Data;

import java.util.List;


@Data
public class OrderItemDTO {


    private Long dishId;


    private String dishName;


    private Double price;


    private Integer quantity;

    private String dishType;

    private List<OrderItemOptionDTO> packageSelections;


}
