package com.restaurant.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.restaurant.backend.dto.SalesLine;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.OrderItemRepository;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class SalesDashboardServiceTest {
  private final OrderItemRepository repository = mock(OrderItemRepository.class);
  private final Clock clock =
      Clock.fixed(Instant.parse("2026-10-22T04:00:00Z"), ZoneId.of("Asia/Shanghai"));
  private final SalesDashboardService service = new SalesDashboardService(repository, clock);
  private final LocalDateTime end = LocalDateTime.of(2026, 10, 22, 12, 0);

  @Test
  void aggregatesSnapshotsWithoutDoubleCountingOrdersOrSplittingRenamedDishes() {
    when(repository.findSalesLines(end.minusDays(7), end))
        .thenReturn(
            List.of(
                new SalesLine(1L, end.minusHours(1), 10L, "新菜名", 3, 0.1, 1L, "旧分类", 2L, "新分类"),
                new SalesLine(1L, end.minusHours(2), 10L, "旧菜名", 2, 0.2, 1L, "旧分类", 2L, "新分类"),
                new SalesLine(2L, end.minusDays(1), 20L, "套餐", 1, 25.0, null, null, 3L, "套餐分类")));
    var result = service.getDashboard(7);
    assertEquals(2, result.orderCount());
    assertEquals(6, result.quantity());
    assertEquals(new BigDecimal("25.70"), result.salesAmount());
    assertEquals(2, result.dishes().size());
    assertEquals("新菜名", result.dishes().get(0).name());
    assertEquals(5, result.dishes().get(0).quantity());
    assertEquals("旧分类", result.categories().get(0).name());
    assertEquals(1, result.legacyItemCount());
    assertEquals(
        result.salesAmount(),
        result.categories().stream()
            .map(row -> row.salesAmount())
            .reduce(BigDecimal.ZERO, BigDecimal::add));
  }

  @Test
  void returnsZerosForEmptyPeriodAndUsesExactRollingRanges() {
    for (int days : new int[] {1, 7, 30}) {
      when(repository.findSalesLines(end.minusDays(days), end)).thenReturn(List.of());
      var result = service.getDashboard(days);
      assertEquals(end.minusDays(days), result.from());
      assertEquals(end, result.to());
      assertEquals(new BigDecimal("0.00"), result.salesAmount());
      assertTrue(result.dishes().isEmpty());
    }
  }

  @Test
  void missingHistoricalClassificationHasExplicitBucket() {
    when(repository.findSalesLines(any(), any()))
        .thenReturn(
            List.of(
                new SalesLine(
                    1L, end.minusHours(1), null, "已删除菜品", 1, 12.0, null, null, null, null)));
    assertEquals("未分类／历史分类缺失", service.getDashboard(1).categories().get(0).name());
  }

  @Test
  void invalidRangesNeverQueryDatabase() {
    for (int days : new int[] {0, -1, 2, 365})
      assertThrows(BusinessException.class, () -> service.getDashboard(days));
    verifyNoInteractions(repository);
  }
}
