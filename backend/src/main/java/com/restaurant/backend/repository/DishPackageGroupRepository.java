package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishPackageGroup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DishPackageGroupRepository extends JpaRepository<DishPackageGroup, Long> {

  @Query(
      "select g from DishPackageGroup g where g.packageDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and g.packageDish.id=:packageDishId and g.status=:status order by g.sortOrder,g.id")
  List<DishPackageGroup> findByPackageDish_IdAndStatusOrderBySortOrderAscIdAsc(
      Long packageDishId, Integer status);

  @Query(
      "select g from DishPackageGroup g where g.packageDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and g.packageDish.id=:packageDishId order by g.sortOrder,g.id")
  List<DishPackageGroup> findByPackageDish_IdOrderBySortOrderAscIdAsc(Long packageDishId);

  @Query(
      "select (count(g)>0) from DishPackageGroup g where g.packageDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and g.packageDish.id=:packageDishId")
  boolean existsByPackageDish_Id(Long packageDishId);
}
