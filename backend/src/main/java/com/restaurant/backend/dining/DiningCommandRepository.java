package com.restaurant.backend.dining;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiningCommandRepository extends JpaRepository<DiningCommand, Long> {
  Optional<DiningCommand> findByBillIdAndRequestId(Long billId, String requestId);
}
