package com.restaurant.backend.repository;

import com.restaurant.backend.entity.RestaurantTable;
import java.util.List;
import org.springframework.data.jpa.repository.Query;

public interface RestaurantTableRepository extends RestaurantOwnedRepository<RestaurantTable> {
  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select t from RestaurantTable t where t.id=:id and t.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  java.util.Optional<RestaurantTable> locked(Long id);

  /** 根据标准化后的餐桌编号查询。 */
  @Query(
      "select t from RestaurantTable t where t.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and t.tableCode=:tableCode")
  RestaurantTable findByTableCode(String tableCode);

  /** 顾客查询已启用餐桌。 */
  @Query(
      "select t from RestaurantTable t where t.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and t.tableCode=:tableCode and t.status=:status")
  RestaurantTable findByTableCodeAndStatus(String tableCode, Integer status);

  /** 商家按照ID正序查询全部餐桌。 */
  @Query(
      "select t from RestaurantTable t where t.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} order by t.id")
  List<RestaurantTable> findAllByOrderByIdAsc();
}
