package com.restaurant.backend.report;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;

/** 后端是文件名唯一来源；文件系统禁用字符只影响显示标签，不改变查询条件。 */
public final class OrderExportFileName {
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMdd");
  private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

  private OrderExportFileName() {}

  public static String create(OrderQueryFilter filter, LocalDateTime beijingTime) {
    var parts = new ArrayList<String>();
    parts.add("订单导出");
    if (filter.from() != null && filter.to() != null)
      parts.add(filter.from().format(DATE) + "-" + filter.to().format(DATE));
    else if (filter.from() != null) parts.add(filter.from().format(DATE) + "起");
    else if (filter.to() != null) parts.add("截至" + filter.to().format(DATE));
    else parts.add("全部日期");
    parts.add(
        filter.status() == null
            ? "全部状态"
            : new String[] {"待支付", "已支付待接单", "制作中", "已完成", "已取消"}[filter.status()]);
    parts.add(filter.orderType() == null ? "全部方式" : filter.orderType() == 0 ? "桌号点餐" : "到店取餐");
    if (filter.orderId() != null) parts.add("订单ID" + filter.orderId());
    if (!filter.code().isBlank()) {
      String label = filter.code().replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}\\s\\p{Z}]+", "-");
      // 控制最终UTF-8文件名长度，兼容手机文件系统；长编号仅缩短文件名标签。
      if (label.codePointCount(0, label.length()) > 16)
        label = label.substring(0, label.offsetByCodePoints(0, 16)) + "等";
      parts.add("编号" + label);
    }
    parts.add(beijingTime.format(TIME));
    return String.join("_", parts) + ".xlsx";
  }
}
