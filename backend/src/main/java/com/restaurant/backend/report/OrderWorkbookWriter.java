package com.restaurant.backend.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

/** 只写真正的 XLSX；所有业务文本强制使用字符串单元格，不创建公式或超链接。 */
@Component
public class OrderWorkbookWriter {
  public byte[] write(List<OrderReportVO> orders, OrderQueryFilter filter) {
    try (var book = new XSSFWorkbook();
        var output = new ByteArrayOutputStream()) {
      var header = book.createCellStyle();
      var font = book.createFont();
      font.setBold(true);
      font.setColor(IndexedColors.WHITE.getIndex());
      header.setFont(font);
      header.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
      header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
      var money = book.createCellStyle();
      money.setDataFormat(book.createDataFormat().getFormat("0.00"));
      var summary =
          sheet(book, "订单汇总", header, "订单编号（ID）", "创建时间（北京时间）", "状态", "用餐方式", "桌号／取餐号", "订单金额（元）");
      var details =
          sheet(
              book,
              "商品明细",
              header,
              "订单编号（ID）",
              "明细ID",
              "菜品名称（下单快照）",
              "单价（元）",
              "数量",
              "小计（元）",
              "套餐搭配（下单快照）");
      int index = 1, itemIndex = 1;
      for (var order : orders) {
        var row = summary.createRow(index++);
        text(row, 0, order.id());
        text(row, 1, time(order.createTime()));
        text(row, 2, order.statusName());
        text(row, 3, order.orderTypeName());
        text(row, 4, order.code());
        number(row, 5, order.totalPrice(), money);
        for (var item : order.items()) {
          var detail = details.createRow(itemIndex++);
          text(detail, 0, order.id());
          text(detail, 1, item.id());
          text(detail, 2, item.dishName());
          number(detail, 3, item.price(), money);
          number(detail, 4, item.quantity(), null);
          number(detail, 5, item.subtotal(), money);
          text(detail, 6, item.selections());
        }
      }
      summary.setAutoFilter(
          new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(0, index - 1), 0, 5));
      details.setAutoFilter(
          new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(0, itemIndex - 1), 0, 6));
      details.setColumnWidth(6, 70 * 256);
      var notes = sheet(book, "导出说明", header, "项目", "内容");
      String[][] notesData = {
        {"生成时间（北京时间）", time(LocalDateTime.now(ZoneId.of("Asia/Shanghai")))},
        {"开始日期（含当天）", String.valueOf(filter.from())},
        {"结束日期（含当天）", String.valueOf(filter.to())},
        {"状态编号（空为全部）", String.valueOf(filter.status())},
        {"用餐方式编号（0桌号/1取餐）", String.valueOf(filter.orderType())},
        {"订单ID", String.valueOf(filter.orderId())},
        {"桌号／取餐号", filter.code()},
        {"订单笔数", String.valueOf(orders.size())},
        {"金额说明", "订单金额在汇总表每笔仅出现一次；商品小计含套餐加价，不要重复累加套餐搭配加价。"},
        {"对账提醒", "订单金额不是实际到账金额；待支付、已取消订单可能被筛入，本系统目前没有真实支付或退款凭据。"},
        {"快照与范围", "导出时重新查询全部匹配订单，不限当前页；与较早看到的查询结果之间发生的状态变化会反映在本次导出中。"},
        {"文本说明", "超长单元格会显示明确的截断标记；订单编号为唯一数据库ID，桌号和取餐号不保证唯一。"}
      };
      int n = 1;
      for (var pair : notesData) {
        var row = notes.createRow(n++);
        text(row, 0, pair[0]);
        text(row, 1, pair[1].equals("null") ? "不限" : pair[1]);
      }
      notes.setColumnWidth(1, 95 * 256);
      book.write(output);
      return output.toByteArray();
    } catch (IOException error) {
      throw new IllegalStateException("订单文件生成失败", error);
    }
  }

  private Sheet sheet(Workbook book, String name, CellStyle header, String... columns) {
    var sheet = book.createSheet(name);
    var row = sheet.createRow(0);
    for (int i = 0; i < columns.length; i++) {
      text(row, i, columns[i]);
      row.getCell(i).setCellStyle(header);
      sheet.setColumnWidth(i, (i == 0 ? 20 : 28) * 256);
    }
    sheet.createFreezePane(0, 1);
    return sheet;
  }

  private void text(Row row, int column, Object value) {
    String text = value == null ? "" : String.valueOf(value);
    if (text.length() > 32000) text = text.substring(0, 31980) + "…（内容过长，已截断）";
    row.createCell(column, CellType.STRING).setCellValue(text);
  }

  private void number(Row row, int column, Number value, CellStyle style) {
    if (value == null) {
      text(row, column, "历史数据缺失");
      return;
    }
    var cell = row.createCell(column, CellType.NUMERIC);
    cell.setCellValue(value.doubleValue());
    if (style != null) cell.setCellStyle(style);
  }

  private String time(LocalDateTime value) {
    return value == null ? "" : value.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
  }
}
