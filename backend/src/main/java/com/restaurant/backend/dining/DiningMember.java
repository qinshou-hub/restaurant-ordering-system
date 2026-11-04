package com.restaurant.backend.dining;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "dining_member",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_dining_member",
            columnNames = {"bill_id", "user_id"}))
@Getter
@Setter
public class DiningMember {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "bill_id", nullable = false)
  private Long billId;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "location_verified_until")
  private java.time.Instant locationVerifiedUntil;
}
