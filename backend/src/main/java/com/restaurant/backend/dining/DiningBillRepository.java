package com.restaurant.backend.dining;

import com.restaurant.backend.repository.RestaurantOwnedRepository;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DiningBillRepository extends RestaurantOwnedRepository<DiningBill> {
  @Query(
      "select b from DiningBill b where b.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and b.openedBy=:userId and b.openRequestId=:requestId")
  Optional<DiningBill> openRetry(Long userId, String requestId);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query(
      "select b from DiningBill b where b.id=:id and b.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()}")
  Optional<DiningBill> locked(Long id);

  @Query(
      "select b from DiningBill b where b.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and b.state in ('OPEN','LOCKED','SETTLED') order by b.openedAt")
  List<DiningBill> active();

  @Query(
      "select b from DiningBill b where b.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and b.id in (select m.billId from DiningMember m where m.userId=:userId) order by b.id desc")
  List<DiningBill> mine(Long userId, org.springframework.data.domain.Pageable page);
}
