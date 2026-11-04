package com.restaurant.backend.dining;

import java.util.*;
import org.springframework.data.jpa.repository.*;

public interface DiningBatchRepository extends JpaRepository<DiningBatch, Long> {
  @Query(
      "select b from DiningBatch b where b.bill.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and b.bill.id=:billId order by b.batchNumber,b.id")
  List<DiningBatch> forBill(Long billId);

  @Query(
      "select b from DiningBatch b where b.bill.restaurantId=:#{T(com.restaurant.backend.restaurant.RestaurantContext).requireId()} and b.bill.id=:billId and b.submittedBy=:userId and b.clientRequestId=:requestId")
  Optional<DiningBatch> retry(Long billId, Long userId, String requestId);
}
