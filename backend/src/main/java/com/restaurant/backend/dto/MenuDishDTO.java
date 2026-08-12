package com.restaurant.backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public class MenuDishDTO {

    private Long id;

    private String name;

    private Double price;

    private String description;

    private String imageUrl;

    private String dishType;

    @JsonProperty("package")
    private Boolean packageDish;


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


    public Double getPrice() {
        return price;
    }


    public void setPrice(Double price) {
        this.price = price;
    }


    public String getDescription() {
        return description;
    }


    public void setDescription(String description) {
        this.description = description;
    }


    public String getImageUrl() {
        return imageUrl;
    }


    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }


    public String getDishType() {
        return dishType;
    }


    public void setDishType(String dishType) {
        this.dishType = dishType;
    }


    public Boolean getPackageDish() {
        return packageDish;
    }


    public void setPackageDish(Boolean packageDish) {
        this.packageDish = packageDish;
    }

}
