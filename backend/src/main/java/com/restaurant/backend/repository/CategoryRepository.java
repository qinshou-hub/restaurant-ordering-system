package com.restaurant.backend.repository;

import com.restaurant.backend.entity.Category;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends RestaurantOwnedRepository<Category> {

  /** 顾客查询启用分类，按照ID正序。 */
  @Query(
      "select c from Category c where c.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and c.status=:status order by c.sortOrder,c.id")
  List<Category> findByStatusOrderBySortOrderAscIdAsc(Integer status);

  /** 商家查询全部分类，按照ID正序。 */
  @Query(
      "select c from Category c where c.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} order by c.sortOrder,c.id")
  List<Category> findAllByOrderBySortOrderAscIdAsc();

  @Query(
      "select coalesce(max(c.sortOrder), -1) from Category c where c.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  Integer findMaxSortOrder();

  /** 新增时判断分类名称是否存在。 */
  @Query(
      "select (count(c)>0) from Category c where c.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and lower(c.name)=lower(:name)")
  boolean existsByNameIgnoreCase(String name);

  /** 修改时判断名称是否被其他分类使用。 */
  @Query(
      "select (count(c)>0) from Category c where c.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and lower(c.name)=lower(:name) and c.id<>:id")
  boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
