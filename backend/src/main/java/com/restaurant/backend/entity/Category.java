package com.restaurant.backend.entity;


import jakarta.persistence.*;
import lombok.Data;


@Data
@Entity
public class Category {


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;


    private String name;


    private Integer status;

}
