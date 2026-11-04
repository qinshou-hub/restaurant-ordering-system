package com.restaurant.backend.report;

import com.restaurant.backend.common.OrderStatus;
import com.restaurant.backend.common.OrderType;
import com.restaurant.backend.dto.AdminPage;
import com.restaurant.backend.exception.BusinessException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class OrderReportService {
  public static final int MAX_EXPORT_ORDERS = 1000;
  public static final int MAX_DETAIL_ROWS = 10000;
  private final Semaphore exportSlots = new Semaphore(2);
  private final OrderReportRepository repository;
  private final OrderWorkbookWriter writer;

  public OrderReportService(OrderReportRepository repository, OrderWorkbookWriter writer) {
    this.repository = repository;
    this.writer = writer;
  }

  public AdminPage<OrderReportVO> search(OrderQueryFilter filter, int page, int size) {
    if (page < 0 || page > 10000 || size < 1 || size > 50)
      throw new BusinessException("分页参数无效，每页最多50条");
    long total = repository.count(filter);
    List<OrderReportVO> rows =
        total == 0 ? List.of() : details(repository.summaries(filter, page * size, size));
    return new AdminPage<>(rows, page, size, total, (int) ((total + size - 1) / size));
  }

  /** 导出时重新应用已提交的筛选条件，不信任客户端传入的订单列表或金额。 */
  public byte[] export(OrderQueryFilter filter) {
    if (!exportSlots.tryAcquire()) throw new BusinessException("当前导出繁忙，请稍后重试");
    try {
      long count = repository.count(filter);
      if (count == 0) throw new BusinessException("没有符合条件的订单，无法导出");
      if (count > MAX_EXPORT_ORDERS) throw new BusinessException("一次最多导出1000笔订单，请缩小查询范围");
      return writer.write(details(repository.summaries(filter, 0, MAX_EXPORT_ORDERS)), filter);
    } finally {
      exportSlots.release();
    }
  }

  private List<OrderReportVO> details(List<OrderReportRepository.Summary> orders) {
    if (orders.isEmpty()) return List.of();
    var ids = orders.stream().map(OrderReportRepository.Summary::id).toList();
    if (repository.itemCount(ids) > MAX_DETAIL_ROWS)
      throw new BusinessException("商品明细超过10000行，请缩小范围或减少每页数量");
    if (repository.optionCount(ids) > 50000) throw new BusinessException("套餐搭配明细过多，请缩小查询范围");
    var options =
        repository.options(ids).stream()
            .collect(
                Collectors.groupingBy(
                    OrderReportRepository.OptionLine::itemId,
                    LinkedHashMap::new,
                    Collectors.toList()));
    Map<Long, List<OrderReportVO.Item>> items = new HashMap<>();
    for (var line : repository.items(ids)) {
      String selections =
          options.getOrDefault(line.id(), List.of()).stream()
              .map(
                  o ->
                      o.groupName()
                          + "："
                          + o.dishName()
                          + " ×"
                          + o.quantity()
                          + "（单份加价¥"
                          + o.price()
                          + "）")
              .collect(Collectors.joining("；"));
      BigDecimal price = money(line.price());
      items
          .computeIfAbsent(line.orderId(), key -> new ArrayList<>())
          .add(
              new OrderReportVO.Item(
                  line.id(),
                  line.name(),
                  price,
                  line.quantity(),
                  price == null || line.quantity() == null
                      ? null
                      : price.multiply(BigDecimal.valueOf(line.quantity())),
                  selections));
    }
    return orders.stream()
        .map(
            o ->
                new OrderReportVO(
                    o.id(),
                    o.createTime(),
                    o.status(),
                    OrderStatus.getName(o.status()),
                    money(o.totalPrice()),
                    o.orderType(),
                    OrderType.getName(o.orderType()),
                    Integer.valueOf(0).equals(o.orderType())
                            && o.tableCode() != null
                            && !o.tableCode().isBlank()
                        ? o.tableCode()
                        : o.orderCode(),
                    items.getOrDefault(o.id(), List.of())))
        .toList();
  }

  private static BigDecimal money(Double amount) {
    return amount == null || !Double.isFinite(amount)
        ? null
        : BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
  }
}
