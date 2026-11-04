package com.restaurant.backend.report;

import com.restaurant.backend.exception.BusinessException;
import java.time.LocalDate;

/** 查询和导出共用同一份校验、同一组条件；日期按北京时间的创建日期计算。 */
public record OrderQueryFilter(
    LocalDate from, LocalDate to, Integer status, Long orderId, String code, Integer orderType) {
  public OrderQueryFilter {
    if (from != null && to != null && from.isAfter(to)) throw new BusinessException("开始日期不能晚于结束日期");
    if (to != null && to.getYear() >= 9999) throw new BusinessException("结束日期超出范围");
    if (status != null && (status < 0 || status > 4)) throw new BusinessException("订单状态无效");
    if (orderType != null && orderType != 0 && orderType != 1)
      throw new BusinessException("用餐方式无效");
    if (orderId != null && orderId <= 0) throw new BusinessException("订单ID必须为正整数");
    code = code == null ? "" : code.trim();
    if (code.length() > 30 || code.codePoints().anyMatch(Character::isISOControl))
      throw new BusinessException("桌号或取餐号格式无效");
  }
}
