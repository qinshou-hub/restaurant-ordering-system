package com.restaurant.backend.dto;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@JsonPropertyOrder({"id", "name", "dishes"})
@Getter
@Setter
public class MenuCategoryDTO {

  private Long id;

  private String name;

  private List<MenuDishDTO> dishes;
}
