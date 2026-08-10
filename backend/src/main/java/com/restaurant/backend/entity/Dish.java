package com.restaurant.backend.entity;


import jakarta.persistence.*;
import lombok.Data;


@Data
@Entity
public class Dish {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    private String name;


    private Double price;


    private String description;


    private String imageUrl;


    private Integer status;


    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

}