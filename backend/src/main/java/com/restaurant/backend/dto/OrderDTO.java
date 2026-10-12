package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class OrderDTO {

  private String clientRequestId;

  private List<OrderItemDTO> items;

  private String remark;

  private Integer orderType;

  /**
   * 堂食订单的餐桌编号。
   *
   * <p>例如： A01 A05
   */
  private String tableCode;

  private String orderCode;
}
