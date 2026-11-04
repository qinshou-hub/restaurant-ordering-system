package com.restaurant.backend.dining;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "dining_command",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_dining_command",
            columnNames = {"bill_id", "request_id"}))
@Getter
@Setter
public class DiningCommand {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "bill_id", nullable = false)
  private Long billId;

  @Column(name = "request_id", nullable = false, length = 64)
  private String requestId;

  @Column(name = "payload_hash", nullable = false, length = 64)
  private String payloadHash;
}
