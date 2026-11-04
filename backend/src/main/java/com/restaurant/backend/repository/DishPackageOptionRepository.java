package com.restaurant.backend.repository;

import com.restaurant.backend.entity.DishPackageOption;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DishPackageOptionRepository extends JpaRepository<DishPackageOption, Long> {

  @Query(
      """
            select option
            from DishPackageOption option
            join fetch option.group packageGroup
            join fetch option.optionDish optionDish
            join fetch optionDish.category optionCategory
            where packageGroup.packageDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and optionDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and packageGroup.id in :groupIds
              and option.status = 1
              and optionDish.status = 1
              and optionDish.dishType = com.restaurant.backend.common.DishType.NORMAL
              and optionCategory.status = 1
            order by packageGroup.sortOrder asc,
                     packageGroup.id asc,
                     option.additionalPrice asc,
                     option.sortOrder asc,
                     option.id asc
            """)
  List<DishPackageOption> findAvailableByGroupIds(@Param("groupIds") List<Long> groupIds);

  @Query(
      """
            select option
            from DishPackageOption option
            join fetch option.group packageGroup
            join fetch option.optionDish optionDish
            where packageGroup.packageDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and optionDish.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and packageGroup.id in :groupIds
            order by packageGroup.sortOrder asc,
                     packageGroup.id asc,
                     option.sortOrder asc,
                     option.id asc
            """)
  List<DishPackageOption> findManagerByGroupIds(@Param("groupIds") List<Long> groupIds);
}
