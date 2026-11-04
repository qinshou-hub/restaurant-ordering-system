package com.restaurant.backend.service;

import com.restaurant.backend.dto.SalesDashboardVO;
import com.restaurant.backend.dto.SalesDashboardVO.SalesRow;
import com.restaurant.backend.dto.SalesLine;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.OrderItemRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 单餐厅销售看板。区间以北京时间计算，使用下单时间和当前订单状态。 */
@Service
public class SalesDashboardService {
  private final OrderItemRepository repository;
  private final Clock clock;

  @Autowired
  public SalesDashboardService(OrderItemRepository repository) {
    this(repository, Clock.system(ZoneId.of("Asia/Shanghai")));
  }

  SalesDashboardService(OrderItemRepository repository, Clock clock) {
    this.repository = repository;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public SalesDashboardVO getDashboard(int days) {
    if (!Set.of(1, 7, 30).contains(days)) throw new BusinessException("统计范围只能选择1、7或30天");
    LocalDateTime to = LocalDateTime.now(clock);
    LocalDateTime from = to.minusDays(days);
    List<SalesLine> lines = repository.findSalesLines(from, to);
    Map<Long, Totals> dishes = new LinkedHashMap<>();
    Map<Long, Totals> categories = new LinkedHashMap<>();
    Set<Long> orderIds = new HashSet<>();
    BigDecimal amount = BigDecimal.ZERO;
    long quantity = 0, legacy = 0;
    for (SalesLine line : lines) {
      if (line.quantity() == null
          || line.quantity() <= 0
          || line.price() == null
          || !Double.isFinite(line.price())
          || line.price() < 0) {
        throw new BusinessException("存在无效的历史订单金额或数量，请先核对订单数据");
      }
      BigDecimal subtotal =
          BigDecimal.valueOf(line.price()).multiply(BigDecimal.valueOf(line.quantity()));
      orderIds.add(line.orderId());
      quantity += line.quantity();
      amount = amount.add(subtotal);
      add(dishes, line.dishId(), line.dishName(), "历史菜品", line.quantity(), subtotal);
      boolean snapshot = line.categoryIdSnapshot() != null;
      if (!snapshot) legacy++;
      add(
          categories,
          snapshot ? line.categoryIdSnapshot() : line.currentCategoryId(),
          snapshot ? line.categoryNameSnapshot() : line.currentCategoryName(),
          "未分类／历史分类缺失",
          line.quantity(),
          subtotal);
    }
    return new SalesDashboardVO(
        days,
        from,
        to,
        orderIds.size(),
        quantity,
        money(amount),
        legacy,
        rows(dishes),
        rows(categories));
  }

  private static void add(
      Map<Long, Totals> target,
      Long id,
      String name,
      String fallback,
      long quantity,
      BigDecimal amount) {
    // 查询按时间倒序，相同ID采用最近一笔成交的名称；改名不会拆成两道菜。
    Totals totals =
        target.computeIfAbsent(
            id, key -> new Totals(name == null || name.isBlank() ? fallback : name));
    totals.quantity += quantity;
    totals.amount = totals.amount.add(amount);
  }

  private static List<SalesRow> rows(Map<Long, Totals> values) {
    return values.entrySet().stream()
        .map(
            entry ->
                new SalesRow(
                    entry.getKey(),
                    entry.getValue().name,
                    entry.getValue().quantity,
                    money(entry.getValue().amount)))
        .sorted(
            Comparator.comparingLong(SalesRow::quantity)
                .reversed()
                .thenComparing(SalesRow::salesAmount, Comparator.reverseOrder())
                .thenComparing(SalesRow::name))
        .toList();
  }

  private static BigDecimal money(BigDecimal value) {
    return value.setScale(2, RoundingMode.HALF_UP);
  }

  private static class Totals {
    final String name;
    long quantity;
    BigDecimal amount = BigDecimal.ZERO;

    Totals(String name) {
      this.name = name;
    }
  }
}
