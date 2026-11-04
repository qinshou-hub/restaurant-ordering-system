package com.restaurant.backend.repository;

import com.restaurant.backend.restaurant.RestaurantOwned;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.NoRepositoryBean;
import org.springframework.data.repository.query.Param;

/** 基础 ID、全量和批量读取也带餐厅条件，不能被继承的 JPA 默认方法绕过。 */
@NoRepositoryBean
public interface RestaurantOwnedRepository<T extends RestaurantOwned>
    extends JpaRepository<T, Long> {
  @Override
  @Query(
      "select e from #{#entityName} e where e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  List<T> findAll(org.springframework.data.domain.Sort sort);

  @Override
  @Query(
      value =
          "select e from #{#entityName} e where e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}",
      countQuery =
          "select count(e) from #{#entityName} e where e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  org.springframework.data.domain.Page<T> findAll(
      org.springframework.data.domain.Pageable pageable);

  @Override
  default T getReferenceById(Long id) {
    return findById(id)
        .orElseThrow(() -> new com.restaurant.backend.exception.BusinessException("对象不存在或不属于当前餐厅"));
  }

  @Override
  default T getById(Long id) {
    return getReferenceById(id);
  }

  @Override
  default T getOne(Long id) {
    return getReferenceById(id);
  }

  // 批量 SQL 删除会绕过实体校验与级联，禁止作为经营业务的捷径。
  @Override
  default void deleteAllInBatch() {
    throw new UnsupportedOperationException("禁止无范围批量删除");
  }

  @Override
  default void deleteAllInBatch(Iterable<T> entities) {
    throw new UnsupportedOperationException("请逐个校验所属餐厅后删除");
  }

  @Override
  default void deleteAllByIdInBatch(Iterable<Long> ids) {
    throw new UnsupportedOperationException("请逐个校验所属餐厅后删除");
  }

  @Override
  @Query(
      "select count(e) from #{#entityName} e where e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  long count();

  @Override
  @Query(
      "select (count(e)>0) from #{#entityName} e where e.id=:id and e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  boolean existsById(@Param("id") Long id);

  @Override
  @Query(
      "select e from #{#entityName} e where e.id=:id and e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  Optional<T> findById(@Param("id") Long id);

  @Override
  @Query(
      "select e from #{#entityName} e where e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  List<T> findAll();

  @Override
  @Query(
      "select e from #{#entityName} e where e.id in :ids and e.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  List<T> findAllById(@Param("ids") Iterable<Long> ids);
}
