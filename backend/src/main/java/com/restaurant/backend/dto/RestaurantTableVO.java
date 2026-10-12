package com.restaurant.backend.dto;

import java.time.LocalDateTime;
import lombok.Data;

@Data
public class RestaurantTableVO {

  private Long id;

  private String tableCode;

  private String tableName;

  /** 0 = 停用 1 = 启用 */
  private Integer status;

  private String statusName;

  private LocalDateTime createTime;
}
