package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishImage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface DishImageRepository
        extends JpaRepository<DishImage, Long> {

    /**
     * 按明确顺序读取指定菜品的全部图片。
     */
    List<DishImage> findByDish_IdOrderBySortOrderAscIdAsc(
            Long dishId
    );

    Optional<DishImage> findByIdAndDish_Id(
            Long id,
            Long dishId
    );

    boolean existsByDish_IdAndContentHash(
            Long dishId,
            String contentHash
    );

}
