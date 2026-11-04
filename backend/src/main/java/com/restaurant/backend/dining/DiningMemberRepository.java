package com.restaurant.backend.dining;

import org.springframework.data.jpa.repository.*;

public interface DiningMemberRepository extends JpaRepository<DiningMember, Long> {
  boolean existsByBillIdAndUserId(Long billId, Long userId);

  java.util.Optional<DiningMember> findByBillIdAndUserId(Long billId, Long userId);
}
