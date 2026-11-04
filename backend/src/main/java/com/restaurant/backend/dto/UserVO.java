package com.restaurant.backend.dto;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class UserVO {

  private Long id;

  private String openid;

  private String nickname;

  private String avatar;

  private LocalDateTime createTime;

  // 用户身份数字
  private Integer role;

  // 身份数字对应的身份
  private String roleName;
  private Long restaurantId;
  private String restaurantName;
  private Integer restaurantOrderMode;
  private String staffRole;
  private String staffRoleName;
  private Boolean staffEnabled;
  private Boolean staffManageDelegated;
  private java.util.Set<String> permissions;
}
