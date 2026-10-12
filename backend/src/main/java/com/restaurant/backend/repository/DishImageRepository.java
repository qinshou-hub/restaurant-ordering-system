package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishImage;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DishImageRepository extends JpaRepository<DishImage, Long> {

  /** 按明确顺序读取指定菜品的全部图片。 */
  List<DishImage> findByDish_IdOrderBySortOrderAscIdAsc(Long dishId);

  Optional<DishImage> findByIdAndDish_Id(Long id, Long dishId);

  boolean existsByDish_IdAndContentHash(Long dishId, String contentHash);
}
