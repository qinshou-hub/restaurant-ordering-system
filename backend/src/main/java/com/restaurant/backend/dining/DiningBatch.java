package com.restaurant.backend.dining;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(
    name = "dining_batch",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_dining_batch_request",
            columnNames = {"bill_id", "submitted_by", "client_request_id"}))
@Getter
@Setter
public class DiningBatch {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "bill_id", nullable = false)
  private DiningBill bill;

  @Column(name = "submitted_by", nullable = false)
  private Long submittedBy;

  @Column(name = "batch_number", nullable = false)
  private Integer batchNumber;

  @Column(name = "client_request_id", nullable = false, length = 64)
  private String clientRequestId;

  @Column(name = "request_hash", nullable = false, length = 64)
  private String requestHash;

  @Column(nullable = false, length = 20)
  private String state = "PENDING";

  @Column(length = 200)
  private String rejectionReason;

  @Column(length = 200)
  private String remark;

  @Column(name = "submitted_at", nullable = false)
  private LocalDateTime submittedAt = LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai"));

  private LocalDateTime confirmedAt;
  private LocalDateTime readyAt;
  private Integer kitchenAcknowledgedReturns = 0;

  @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL)
  @OrderBy("id")
  private List<DiningLine> lines = new ArrayList<>();
}
