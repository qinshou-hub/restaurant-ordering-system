package com.restaurant.backend.dining;

import com.restaurant.backend.entity.User;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.UserRepository;
import com.restaurant.backend.restaurant.RestaurantContext;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DiningReportService {
  private final EntityManager em;
  private final DiningService service;
  private final UserRepository users;

  public DiningReportService(EntityManager em, DiningService service, UserRepository users) {
    this.em = em;
    this.service = service;
    this.users = users;
  }

  private void merchant(Long id) {
    User u = users.findById(id).orElseThrow(() -> new BusinessException("账号不存在"));
    if (u.getRole() != 1 || !Objects.equals(u.getRestaurantId(), RestaurantContext.requireId()))
      throw new BusinessException("仅本餐厅商家可以查询");
  }

  public record Page(List<DiningService.BillSummary> items, long total, int page, int totalPages) {}

  public Page search(LocalDate from, LocalDate to, String state, int page, Long actor) {
    merchant(actor);
    validate(from, to, state, page);
    var args = conditions(from, to, state);
    long count =
        em.createQuery("select count(b) from DiningBill b where " + args, Long.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("from", from.atStartOfDay())
            .setParameter("to", to.plusDays(1).atStartOfDay())
            .getSingleResult();
    var rows =
        em.createQuery(
                "select b from DiningBill b where " + args + " order by b.openedAt desc,b.id desc",
                DiningBill.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("from", from.atStartOfDay())
            .setParameter("to", to.plusDays(1).atStartOfDay())
            .setFirstResult(page * 20)
            .setMaxResults(20)
            .getResultList();
    return new Page(service.summaries(rows), count, page, (int) ((count + 19) / 20));
  }

  private void validate(LocalDate from, LocalDate to, String state, int page) {
    if (from == null
        || to == null
        || from.isAfter(to)
        || to.getYear() >= 9999
        || page < 0
        || page > 10000
        || !Set.of("ALL", "OPEN", "LOCKED", "SETTLED", "CLOSED", "CANCELED")
            .contains(state == null ? "" : state)) throw new BusinessException("请选择有效日期、状态或页码");
  }

  private String conditions(LocalDate from, LocalDate to, String state) {
    return "b.restaurantId=:r and b.openedAt>=:from and b.openedAt<:to"
        + ("ALL".equals(state) ? "" : " and b.state='" + state + "'");
  }

  public byte[] export(LocalDate from, LocalDate to, String state, Long actor) {
    merchant(actor);
    validate(from, to, state, 0);
    var records =
        em.createQuery(
                "select b from DiningBill b where "
                    + conditions(from, to, state)
                    + " order by b.id",
                DiningBill.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("from", from.atStartOfDay())
            .setParameter("to", to.plusDays(1).atStartOfDay())
            .setMaxResults(1001)
            .getResultList();
    if (records.size() > 1000) throw new BusinessException("导出最多1000次用餐，请缩小筛选范围");
    if (records.isEmpty()) throw new BusinessException("没有匹配的堂食账单");
    var ids = records.stream().map(DiningBill::getId).toList();
    long lineCount =
        em.createQuery(
                "select count(l) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.id in :ids",
                Long.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("ids", ids)
            .getSingleResult();
    if (lineCount > 10000) throw new BusinessException("导出最多10000行菜品，请缩小筛选范围");
    try (var book = new XSSFWorkbook();
        var bytes = new java.io.ByteArrayOutputStream()) {
      Sheet bills =
          sheet(
              book,
              "用餐总账单",
              "总账单编号",
              "桌号",
              "状态",
              "开台时间（北京时间）",
              "结清时间（北京时间）",
              "应收金额",
              "已收金额",
              "线下收款方式",
              "待确认金额");
      Sheet batches = sheet(book, "加菜批次", "总账单编号", "批次编号", "批次序号", "制作状态", "提交时间（北京时间）", "有效金额");
      Sheet lines =
          sheet(
              book,
              "菜品明细",
              "总账单编号",
              "批次编号",
              "明细编号",
              "菜品名称快照",
              "分类快照",
              "单价",
              "提交份数",
              "退菜份数",
              "有效份数",
              "有效小计",
              "套餐搭配快照",
              "套餐搭配快照（续）",
              "核对状态",
              "拒绝原因");
      for (var b : records) {
        var view = service.detail(b.getId(), actor, true);
        row(
            bills,
            b.getId(),
            b.getTableCode(),
            b.getState(),
            b.getOpenedAt(),
            b.getSettledAt(),
            view.total(),
            b.getPaidAmount(),
            b.getPaymentMethod(),
            view.pendingTotal());
        var raw =
            em.createQuery(
                    "select b from DiningBatch b where b.bill.restaurantId=:r and b.bill.id=:id order by b.batchNumber",
                    DiningBatch.class)
                .setParameter("r", RestaurantContext.requireId())
                .setParameter("id", b.getId())
                .getResultList();
        for (var batch : raw) {
          row(
              batches,
              b.getId(),
              batch.getId(),
              batch.getBatchNumber(),
              batch.getState(),
              batch.getSubmittedAt(),
              Set.of("PENDING", "REJECTED").contains(batch.getState())
                  ? BigDecimal.ZERO
                  : DiningService.total(batch));
          for (var l : batch.getLines()) {
            String options =
                l.getOptions().stream()
                    .map(o -> o.getGroupName() + "：" + o.getDishName() + " ×" + o.getQuantity())
                    .collect(java.util.stream.Collectors.joining("；"));
            // 一行最多100个搭配；用续列保留全文，避免超过Excel单元格32767字符限制。
            row(
                lines,
                b.getId(),
                batch.getId(),
                l.getId(),
                l.getDishName(),
                l.getCategoryName(),
                l.getUnitPrice(),
                l.getQuantity(),
                l.getReturnedQuantity(),
                Set.of("PENDING", "REJECTED").contains(batch.getState())
                    ? 0
                    : l.getQuantity() - l.getReturnedQuantity(),
                Set.of("PENDING", "REJECTED").contains(batch.getState())
                    ? BigDecimal.ZERO
                    : l.netTotal(),
                options.substring(0, Math.min(32000, options.length())),
                options.length() > 32000 ? options.substring(32000) : "",
                batch.getState(),
                batch.getRejectionReason());
          }
        }
      }
      for (var s : book) {
        s.createFreezePane(0, 1);
        s.setAutoFilter(
            new org.apache.poi.ss.util.CellRangeAddress(
                0, s.getLastRowNum(), 0, s.getRow(0).getLastCellNum() - 1));
        for (int i = 0; i < s.getRow(0).getLastCellNum(); i++) s.setColumnWidth(i, 24 * 256);
      }
      var moneyStyle = book.createCellStyle();
      moneyStyle.setDataFormat(book.createDataFormat().getFormat("0.00"));
      var headingStyle = book.createCellStyle();
      headingStyle.setFillForegroundColor(IndexedColors.LIGHT_CORNFLOWER_BLUE.getIndex());
      headingStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
      var font = book.createFont();
      font.setBold(true);
      headingStyle.setFont(font);
      for (var s : book) {
        for (var cell : s.getRow(0)) cell.setCellStyle(headingStyle);
        int[] moneyColumns =
            s == bills ? new int[] {5, 6, 8} : s == batches ? new int[] {5} : new int[] {5, 9};
        for (int i = 1; i <= s.getLastRowNum(); i++)
          for (int column : moneyColumns) s.getRow(i).getCell(column).setCellStyle(moneyStyle);
      }
      book.write(bytes);
      return bytes.toByteArray();
    } catch (java.io.IOException e) {
      throw new IllegalStateException("堂食导出失败", e);
    }
  }

  private Sheet sheet(XSSFWorkbook b, String name, String... headers) {
    Sheet s = b.createSheet(name);
    row(s, (Object[]) headers);
    return s;
  }

  public byte[] reviewSheet(Long billId, Long batchId, Long actor) {
    merchant(actor);
    var bill = service.detail(billId, actor, true);
    var batch =
        bill.batches().stream()
            .filter(b -> b.id().equals(batchId))
            .findFirst()
            .orElseThrow(() -> new BusinessException("批次不存在"));
    if (!"PENDING".equals(batch.state())) throw new BusinessException("该批次已处理，请刷新后查看账单");
    try (var book = new XSSFWorkbook();
        var bytes = new java.io.ByteArrayOutputStream()) {
      Sheet s = book.createSheet("核对单（非制作单）");
      row(s, "核对单 · 未接单，禁止制作");
      row(s, "桌号", bill.tableCode(), "总账单", billId);
      row(s, "批次", batchId, "提交时间", batch.submittedAt());
      row(s, "请向顾客确认菜品、数量和备注；仅商家接单后才能送厨");
      row(s, "菜品", "份数", "单价", "金额", "搭配");
      var raw = em.find(DiningBatch.class, batchId);
      for (var l : raw.getLines()) {
        row(s, l.getDishName(), l.getQuantity(), l.getUnitPrice(), l.netTotal(), "");
        for (var o : l.getOptions())
          row(s, "搭配", o.getQuantity(), "", "", o.getGroupName() + "：" + o.getDishName());
      }
      row(s, "待确认金额", batch.total());
      row(s, "备注", batch.remark());
      row(s, "顾客核对：________", "服务员：________");
      for (int i = 0; i < 5; i++) s.setColumnWidth(i, (i == 0 || i == 4 ? 30 : 20) * 256);
      s.getPrintSetup().setLandscape(true);
      s.getPrintSetup().setPaperSize(PrintSetup.A4_PAPERSIZE);
      s.getPrintSetup().setFitWidth((short) 1);
      s.getPrintSetup().setFitHeight((short) 0);
      s.setFitToPage(true);
      book.write(bytes);
      return bytes.toByteArray();
    } catch (java.io.IOException e) {
      throw new IllegalStateException("核对单生成失败", e);
    }
  }

  private void row(Sheet s, Object... values) {
    Row r = s.createRow(s.getPhysicalNumberOfRows());
    for (int i = 0; i < values.length; i++) {
      var cell = r.createCell(i);
      Object v = values[i];
      if (v instanceof Number n && !(v instanceof Long)) cell.setCellValue(n.doubleValue());
      else cell.setCellValue(v == null ? "" : v.toString());
    }
  }

  public Map<String, Object> analytics(int days, Long actor) {
    merchant(actor);
    if (!Set.of(1, 7, 30).contains(days)) throw new BusinessException("仅支持近1、7、30天");
    LocalDateTime end = LocalDateTime.now(ZoneId.of("Asia/Shanghai")), start = end.minusDays(days);
    var received =
        em.createQuery(
                "select coalesce(sum(b.paidAmount),0) from DiningBill b where b.restaurantId=:r and b.state in ('SETTLED','CLOSED') and b.settledAt>=:start and b.settledAt<:end",
                BigDecimal.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("start", start)
            .setParameter("end", end)
            .getSingleResult();
    var unsettled =
        em.createQuery(
                "select coalesce(sum(l.unitPrice*(l.quantity-l.returnedQuantity)),0) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.state in ('OPEN','LOCKED') and l.batch.state in ('MAKING','READY','SERVED')",
                BigDecimal.class)
            .setParameter("r", RestaurantContext.requireId())
            .getSingleResult();
    var made =
        em.createQuery(
                "select coalesce(sum(l.quantity-l.returnedQuantity),0) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.state='SERVED' and l.batch.submittedAt>=:start and l.batch.submittedAt<:end",
                Long.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("start", start)
            .setParameter("end", end)
            .getSingleResult();
    var meals =
        em.createQuery(
                "select count(b) from DiningBill b where b.restaurantId=:r and b.state in ('SETTLED','CLOSED') and b.settledAt>=:start and b.settledAt<:end",
                Long.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("start", start)
            .setParameter("end", end)
            .getSingleResult();
    var sales =
        em.createQuery(
                "select new com.restaurant.backend.dining.DiningReportService$Sale(l.dishId,l.dishName,l.categoryName,sum(l.quantity-l.returnedQuantity),sum(l.unitPrice*(l.quantity-l.returnedQuantity))) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.state in ('SETTLED','CLOSED') and l.batch.bill.settledAt>=:start and l.batch.bill.settledAt<:end and l.batch.state='SERVED' and l.quantity>l.returnedQuantity group by l.dishId,l.dishName,l.categoryName order by sum(l.quantity-l.returnedQuantity) desc,l.dishId",
                Sale.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("start", start)
            .setParameter("end", end)
            .setMaxResults(1000)
            .getResultList();
    var categories =
        em.createQuery(
                "select new com.restaurant.backend.dining.DiningReportService$CategorySale(coalesce(l.categoryName,'未分类'),sum(l.quantity-l.returnedQuantity),sum(l.unitPrice*(l.quantity-l.returnedQuantity))) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.state in ('SETTLED','CLOSED') and l.batch.bill.settledAt>=:start and l.batch.bill.settledAt<:end and l.batch.state='SERVED' and l.quantity>l.returnedQuantity group by coalesce(l.categoryName,'未分类') order by sum(l.quantity-l.returnedQuantity) desc",
                CategorySale.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("start", start)
            .setParameter("end", end)
            .getResultList();
    return Map.of(
        "sales",
        sales,
        "categories",
        categories,
        "days",
        days,
        "received",
        received,
        "unsettled",
        unsettled,
        "madeQuantity",
        made,
        "settledMeals",
        meals,
        "from",
        start,
        "to",
        end);
  }

  public record Sale(Long dishId, String name, String category, Long quantity, BigDecimal amount) {}

  public record CategorySale(String name, long quantity, BigDecimal amount) {}
}
