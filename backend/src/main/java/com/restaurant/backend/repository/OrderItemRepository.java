package com.restaurant.backend.repository;

import com.restaurant.backend.dto.SalesLine;
import com.restaurant.backend.entity.OrderItem;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
  /** 按创建时间取半开区间，仅统计有效销售状态；分类采用左连接兼容历史数据。 */
  @Query(
      """
      select new com.restaurant.backend.dto.SalesLine(
        o.id, o.createTime, d.id, i.dishName, i.quantity, i.price,
        i.categoryIdSnapshot, i.categoryNameSnapshot, c.id, c.name)
      from OrderItem i join i.orders o left join i.dish d left join d.category c
      where o.restaurantId = :#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and o.createTime >= :from and o.createTime < :to and o.status in (1, 2, 3)
      order by o.createTime desc, i.id desc
      """)
  List<SalesLine> findSalesLines(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
