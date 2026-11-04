package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.restaurant.RestaurantAdminService;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/restaurants")
public class AdminRestaurantController {
  private final RestaurantAdminService service;
  private final com.restaurant.backend.dining.DiningLocationService locations;

  public AdminRestaurantController(
      RestaurantAdminService service,
      com.restaurant.backend.dining.DiningLocationService locations) {
    this.service = service;
    this.locations = locations;
  }

  @GetMapping
  public Object list() {
    return Result.success(service.list());
  }

  @GetMapping("/{id}/location")
  public Object location(@PathVariable Long id, Authentication a) {
    return Result.success(locations.configuration(id, (Long) a.getPrincipal()));
  }

  @PutMapping("/{id}/location")
  public Object location(
      @PathVariable Long id,
      @RequestBody com.restaurant.backend.dining.DiningLocationService.Configuration dto,
      Authentication a) {
    return Result.success(locations.configure(id, dto, (Long) a.getPrincipal()));
  }

  @PostMapping
  public Object create(
      @RequestBody RestaurantAdminService.RestaurantInput dto, Authentication auth) {
    return Result.success(service.save(null, dto, (Long) auth.getPrincipal()));
  }

  @PutMapping("/{id}")
  public Object update(
      @PathVariable Long id,
      @RequestBody RestaurantAdminService.RestaurantInput dto,
      Authentication auth) {
    return Result.success(service.save(id, dto, (Long) auth.getPrincipal()));
  }
}
