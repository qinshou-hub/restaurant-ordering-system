package com.restaurant.backend.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;

/** 成功管理操作的不可变快照；无业务外键，避免对象改名或删除后丢失追溯信息。 */
@Getter
@Entity
@Table(
    name = "audit_log",
    indexes = {
      @Index(name = "idx_audit_time", columnList = "occurred_at,id"),
      @Index(name = "idx_audit_actor_time", columnList = "actor_id,occurred_at"),
      @Index(name = "idx_audit_action_time", columnList = "action,occurred_at")
    })
public class AuditLog {
  /** 对象当时所属餐厅；平台级授权记录可为空，不随账号调店变动。 */
  @lombok.Setter
  @Column(name = "restaurant_id", updatable = false)
  private Long restaurantId;

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "actor_id", nullable = false, updatable = false)
  private Long actorId;

  @Column(name = "actor_name", nullable = false, length = 100, updatable = false)
  private String actorName;

  @Column(name = "actor_role", nullable = false, updatable = false)
  private Integer actorRole;

  @Column(nullable = false, length = 60, updatable = false)
  private String action;

  @Column(name = "object_type", nullable = false, length = 30, updatable = false)
  private String objectType;

  @Column(name = "object_id", updatable = false)
  private Long objectId;

  @Column(name = "object_name", nullable = false, length = 200, updatable = false)
  private String objectName;

  @Column(nullable = false, columnDefinition = "TEXT", updatable = false)
  private String summary;

  @Column(name = "occurred_at", nullable = false, updatable = false)
  private LocalDateTime occurredAt;

  protected AuditLog() {}

  public AuditLog(
      Long actorId,
      String actorName,
      Integer actorRole,
      String action,
      String objectType,
      Long objectId,
      String objectName,
      String summary,
      LocalDateTime occurredAt) {
    this.actorId = actorId;
    this.actorName = actorName;
    this.actorRole = actorRole;
    this.action = action;
    this.objectType = objectType;
    this.objectId = objectId;
    this.objectName = objectName;
    this.summary = summary;
    this.occurredAt = occurredAt;
  }
}
