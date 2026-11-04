package com.restaurant.backend.entity;

import com.restaurant.backend.common.UserRole;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
    name = "users",
    uniqueConstraints = @UniqueConstraint(name = "uk_users_openid", columnNames = "openid"))
public class User {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  // 微信用户唯一标识
  @Column(nullable = false)
  private String openid;

  // 昵称
  private String nickname;

  // 头像
  private String avatar;

  private LocalDateTime createTime;

  @PrePersist
  public void beforeCreate() {

    if (createTime == null) {

      createTime = LocalDateTime.now();
    }

    if (role == null) {

      role = UserRole.CUSTOMER;
    }
  }

  // 用户角色
  // 0 普通顾客
  // 1 商家
  // 2 管理员
  private Integer role;

  /** 商家只能绑定一家餐厅；顾客和平台管理员不绑定。 */
  @Column(name = "restaurant_id")
  private Long restaurantId;

  @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
  @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.VARCHAR)
  @Column(name = "staff_role", length = 20)
  private com.restaurant.backend.staff.StaffPermissions.Role staffRole;

  @Column(name = "staff_enabled")
  private Boolean staffEnabled = true;

  @Column(name = "staff_manage_delegated")
  private Boolean staffManageDelegated = false;
}
