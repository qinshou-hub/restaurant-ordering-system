package com.restaurant.backend.entity;


import com.restaurant.backend.common.DishType;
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


    @Column(length = 500)
    private String description;


    @Column(
            name = "detail_description",
            columnDefinition = "TEXT"
    )
    private String detailDescription;


    @Column(length = 1000)
    private String imageUrl;


    private Integer status;


    @Enumerated(EnumType.STRING)
    @Column(
            name = "dish_type",
            nullable = false,
            length = 20
    )
    private DishType dishType = DishType.NORMAL;


    @ManyToOne
    @JoinColumn(name = "category_id")
    private Category category;

}
