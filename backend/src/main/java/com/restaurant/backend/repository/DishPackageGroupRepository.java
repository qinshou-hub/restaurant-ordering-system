package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishPackageGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DishPackageGroupRepository
        extends JpaRepository<DishPackageGroup, Long> {

    List<DishPackageGroup>
    findByPackageDish_IdAndStatusOrderBySortOrderAscIdAsc(
            Long packageDishId,
            Integer status
    );

    List<DishPackageGroup>
    findByPackageDish_IdOrderBySortOrderAscIdAsc(
            Long packageDishId
    );

    boolean existsByPackageDish_Id(Long packageDishId);
}
