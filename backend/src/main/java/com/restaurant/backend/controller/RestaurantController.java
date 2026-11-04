package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.repository.RestaurantRepository;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/restaurants")
public class RestaurantController {
  private final RestaurantRepository restaurants;

  public record Store(Long id, String name) {}

  public RestaurantController(RestaurantRepository restaurants) {
    this.restaurants = restaurants;
  }

  @GetMapping
  public Object list() {
    return Result.success(
        restaurants.findByStatusOrderByIdAsc(1).stream()
            .map(r -> new Store(r.getId(), r.getName()))
            .toList());
  }
}
