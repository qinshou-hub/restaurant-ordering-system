package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Restaurant;

public interface RestaurantRepository
    extends org.springframework.data.jpa.repository.JpaRepository<Restaurant, Long> {
  java.util.List<Restaurant> findAllByOrderByIdAsc();

  java.util.List<Restaurant> findByStatusOrderByIdAsc(Integer status);
}
