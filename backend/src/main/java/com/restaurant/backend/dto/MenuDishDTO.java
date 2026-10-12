package com.restaurant.backend.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MenuDishDTO {

  private Long id;

  private String name;

  private Double price;

  private String description;

  private String imageUrl;

  private String dishType;

  @JsonProperty("package")
  private Boolean packageDish;
}
