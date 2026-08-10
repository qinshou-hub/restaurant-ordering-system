package com.restaurant.backend.dto;


import lombok.Data;


@Data
public class OrderItemDTO {


    private Long dishId;


    private String dishName;


    private Double price;


    private Integer quantity;


}