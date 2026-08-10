package com.restaurant.backend.repository;


import com.restaurant.backend.entity.RestaurantConfig;
import org.springframework.data.jpa.repository.JpaRepository;


public interface RestaurantConfigRepository
        extends JpaRepository<RestaurantConfig,Long> {


}