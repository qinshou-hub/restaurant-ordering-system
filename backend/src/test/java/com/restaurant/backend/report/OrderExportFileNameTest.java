package com.restaurant.backend.report;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.charset.StandardCharsets;
import java.time.*;
import org.junit.jupiter.api.Test;

class OrderExportFileNameTest {
  private final LocalDateTime time = LocalDateTime.of(2026, 10, 22, 22, 5, 30);

  @Test
  void namesIncludeAllConditionsAndBeijingTimestamp() {
    var filter =
        new OrderQueryFilter(
            LocalDate.of(2026, 10, 1), LocalDate.of(2026, 10, 22), 3, 15L, "A01", 1);
    assertEquals(
        "订单导出_20261001-20261022_已完成_到店取餐_订单ID15_编号A01_20261022-220530.xlsx",
        OrderExportFileName.create(filter, time));
    assertEquals(
        "订单导出_全部日期_全部状态_全部方式_20261022-220530.xlsx",
        OrderExportFileName.create(new OrderQueryFilter(null, null, null, null, null, null), time));
  }

  @Test
  void partialDatesAndZeroValuedFiltersAreNotTreatedAsEmpty() {
    assertEquals(
        "订单导出_20261001起_待支付_桌号点餐_20261022-220530.xlsx",
        OrderExportFileName.create(
            new OrderQueryFilter(LocalDate.of(2026, 10, 1), null, 0, null, null, 0), time));
    assertTrue(
        OrderExportFileName.create(
                new OrderQueryFilter(null, LocalDate.of(2026, 10, 22), null, null, null, null),
                time)
            .contains("截至20261022"));
  }

  @Test
  void unsafeCodeOnlyChangesFileLabelAndRemainsAValidShortBasename() {
    String code = "../A:B\\C\"D*E?F<>|";
    var filter = new OrderQueryFilter(null, null, null, null, code, null);
    String name = OrderExportFileName.create(filter, time);
    assertFalse(name.matches(".*[\\\\/:*?\"<>|\\p{Cntrl}].*"));
    assertEquals(code, filter.code());
    var longCode =
        new OrderQueryFilter(
            LocalDate.of(2026, 10, 1),
            LocalDate.of(2026, 10, 22),
            1,
            Long.MAX_VALUE,
            "桌".repeat(30),
            0);
    String longName = OrderExportFileName.create(longCode, time);
    assertTrue(longName.getBytes(StandardCharsets.UTF_8).length < 240);
    assertTrue(longName.contains("等_"));
  }
}
