package com.restaurant.backend.dto;

import java.util.List;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

@JsonPropertyOrder({
        "id",
        "name",
        "dishes"
})
public class MenuCategoryDTO {

    private Long id;

    private String name;

    private List<MenuDishDTO> dishes;


    public Long getId() {
        return id;
    }


    public void setId(Long id) {
        this.id = id;
    }


    public String getName() {
        return name;
    }


    public void setName(String name) {
        this.name = name;
    }


    public List<MenuDishDTO> getDishes() {
        return dishes;
    }


    public void setDishes(List<MenuDishDTO> dishes) {
        this.dishes = dishes;
    }
}
