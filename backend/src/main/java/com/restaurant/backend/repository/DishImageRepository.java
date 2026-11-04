package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishImage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DishImageRepository extends JpaRepository<DishImage, Long> {

  /** 按明确顺序读取指定菜品的全部图片。 */
  @Query(
      "select i from DishImage i where i.dish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and i.dish.id=:dishId order by i.sortOrder,i.id")
  List<DishImage> findByDish_IdOrderBySortOrderAscIdAsc(Long dishId);

  @Query(
      "select i from DishImage i where i.dish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and i.id=:id and i.dish.id=:dishId")
  Optional<DishImage> findByIdAndDish_Id(Long id, Long dishId);

  @Query(
      "select (count(i)>0) from DishImage i where i.dish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and i.dish.id=:dishId and i.contentHash=:contentHash")
  boolean existsByDish_IdAndContentHash(Long dishId, String contentHash);
}
