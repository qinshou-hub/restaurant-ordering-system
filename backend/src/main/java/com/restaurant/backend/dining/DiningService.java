package com.restaurant.backend.dining;

import com.restaurant.backend.dto.OrderDTO;
import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import com.restaurant.backend.service.OrderService;
import jakarta.persistence.*;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class DiningService {
  private final DiningBillRepository bills;
  private final DiningBatchRepository batches;
  private final DiningMemberRepository members;
  private final DiningCommandRepository commands;
  private final RestaurantTableRepository tables;
  private final UserRepository users;
  private final RestaurantConfigRepository configs;
  private final AuditLogRepository logs;
  private final OrderService pricing;
  private final EntityManager em;
  private final DiningLocationService location;
  private final SecureRandom random = new SecureRandom();
  private final Map<String, Attempt> attempts = new ConcurrentHashMap<>();

  private record Attempt(long minute, int count) {}

  public record Open(Long tableId, String clientRequestId) {}

  public record Join(Long tableId, String joinCode, DiningLocationService.Proof location) {
    public Join(Long tableId, String joinCode) {
      this(tableId, joinCode, null);
    }
  }

  public record Change(
      String clientRequestId,
      String reason,
      Integer quantity,
      BigDecimal expectedTotal,
      String paymentMethod) {}

  public record Line(
      Long id,
      Long dishId,
      String name,
      BigDecimal unitPrice,
      int quantity,
      int returnedQuantity,
      BigDecimal subtotal,
      String options) {}

  public record Batch(
      Long id,
      int number,
      String state,
      LocalDateTime submittedAt,
      boolean mine,
      String remark,
      String rejectionReason,
      BigDecimal total,
      List<Line> lines) {}

  public record Bill(
      Long id,
      Long tableId,
      String tableCode,
      String state,
      String joinCode,
      LocalDateTime openedAt,
      LocalDateTime settledAt,
      BigDecimal total,
      BigDecimal pendingTotal,
      BigDecimal paidAmount,
      String paymentMethod,
      boolean locationVerificationRequired,
      List<Batch> batches) {}

  public record Table(Long id, String code, String name, int status, Long activeBillId) {}

  public DiningService(
      DiningBillRepository bills,
      DiningBatchRepository batches,
      DiningMemberRepository members,
      DiningCommandRepository commands,
      RestaurantTableRepository tables,
      UserRepository users,
      RestaurantConfigRepository configs,
      AuditLogRepository logs,
      OrderService pricing,
      EntityManager em,
      DiningLocationService location) {
    this.bills = bills;
    this.batches = batches;
    this.members = members;
    this.commands = commands;
    this.tables = tables;
    this.users = users;
    this.configs = configs;
    this.logs = logs;
    this.pricing = pricing;
    this.em = em;
    this.location = location;
  }

  private User actor(Long id, int role) {
    User u = users.findById(id).orElseThrow(() -> error("账号不存在"));
    if (!Integer.valueOf(role).equals(u.getRole())
        || (role == 1 && !Objects.equals(u.getRestaurantId(), RestaurantContext.requireId())))
      throw error("当前账号无权操作此餐厅");
    return u;
  }

  private void operatingMode() {
    var restaurant =
        em.find(Restaurant.class, RestaurantContext.requireId(), LockModeType.PESSIMISTIC_READ);
    if (restaurant == null || restaurant.getStatus() != 1) throw error("餐厅已停用");
    var c = configs.findById(restaurant.getId()).orElseThrow(() -> error("餐厅配置缺失"));
    if (!Integer.valueOf(0).equals(c.getOrderMode())) throw error("当前餐厅不是新桌号点餐模式");
  }

  private DiningBill locked(Long id) {
    return bills.locked(id).orElseThrow(() -> error("用餐账单不存在"));
  }

  private void member(DiningBill b, Long userId) {
    if (!members.existsByBillIdAndUserId(b.getId(), userId)) throw error("请先扫描餐桌二维码加入本次用餐");
  }

  private void mutable(DiningBill b) {
    if (!Set.of("OPEN", "LOCKED").contains(b.getState())) throw error("账单已收款或结束，不能再改动菜品");
  }

  private static BusinessException error(String s) {
    return new BusinessException(s);
  }

  private static String requestId(String s) {
    if (s == null || !s.matches("[A-Za-z0-9_-]{8,64}")) throw error("请求编号无效，请重新操作");
    return s;
  }

  private static String reason(Change c) {
    if (c == null || c.reason() == null || c.reason().isBlank() || c.reason().length() > 200)
      throw error("请填写不超过200字的操作原因");
    return c.reason().trim().replaceAll("[\\p{Cntrl}]", " ");
  }

  private static String hash(String s) {
    try {
      return HexFormat.of()
          .formatHex(
              MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  private boolean first(DiningBill b, Change c, String payload) {
    if (c == null) throw error("操作参数不能为空");
    String key = requestId(c.clientRequestId()), digest = hash(payload);
    var prior = commands.findByBillIdAndRequestId(b.getId(), key);
    if (prior.isPresent()) {
      if (!prior.get().getPayloadHash().equals(digest)) throw error("相同请求编号对应不同操作，请刷新核对");
      return false;
    }
    DiningCommand command = new DiningCommand();
    command.setBillId(b.getId());
    command.setRequestId(key);
    command.setPayloadHash(digest);
    commands.save(command);
    return true;
  }

  private String joinCode() {
    String alphabet = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    StringBuilder b = new StringBuilder();
    for (int i = 0; i < 8; i++) b.append(alphabet.charAt(random.nextInt(alphabet.length())));
    return b.toString();
  }

  private void audit(User u, String action, DiningBill bill, String detail) {
    AuditLog log =
        new AuditLog(
            u.getId(),
            u.getNickname() == null ? "用户" : u.getNickname(),
            u.getRole(),
            action,
            "堂食账单",
            bill.getId(),
            "堂食账单 #" + bill.getId() + " · " + bill.getTableCode(),
            detail,
            LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    log.setRestaurantId(RestaurantContext.requireId());
    logs.save(log);
  }

  public Bill open(Open dto, Long userId) {
    operatingMode();
    User u = actor(userId, 1);
    if (dto == null || dto.tableId() == null) throw error("请选择餐桌");
    String request = requestId(dto.clientRequestId());
    // 同一操作人开台串行，保证重试不会开出第二次用餐。
    users.findByIdForOrderCreation(userId).orElseThrow();
    var retry = bills.openRetry(userId, request);
    if (retry.isPresent()) {
      if (!retry.get().getTableId().equals(dto.tableId())) throw error("请求编号已用于其他餐桌");
      return view(retry.get(), userId, true);
    }
    RestaurantTable table = tables.locked(dto.tableId()).orElseThrow(() -> error("餐桌不存在"));
    if (table.getStatus() != 1) throw error("餐桌已停用");
    if (table.getActiveDiningBillId() != null) throw error("该桌仍有未结束用餐，请先处理原账单");
    DiningBill bill = new DiningBill();
    bill.setTableId(table.getId());
    bill.setTableCode(table.getTableCode());
    bill.setJoinCode(joinCode());
    bill.setOpenedBy(userId);
    bill.setOpenRequestId(request);
    bills.saveAndFlush(bill);
    table.setActiveDiningBillId(bill.getId());
    tables.save(table);
    audit(u, "堂食开台", bill, "已开台；入桌码不写入审计");
    return view(bill, userId, true);
  }

  public Bill join(Join dto, Long userId) {
    operatingMode();
    User u = actor(userId, 0);
    rateLimit(userId);
    if (dto == null || dto.tableId() == null) throw error("请扫描有效餐桌二维码");
    // 先只读餐桌指针，再锁本次账单；不占有餐桌锁，避免与结束用餐相互死锁。
    var table = tables.findById(dto.tableId()).orElseThrow(() -> error("餐桌或入桌码不正确"));
    if (table.getStatus() != 1 || table.getActiveDiningBillId() == null)
      throw error("餐桌尚未开台，请联系店员");
    DiningBill bill = locked(table.getActiveDiningBillId());
    if (!"OPEN".equals(bill.getState())) throw error("用餐已锁定，请联系店员");
    var verifiedUntil = location.verify(dto.location(), userId, bill.getId());
    if (!members.existsByBillIdAndUserId(bill.getId(), userId)) {
      DiningMember m = new DiningMember();
      m.setBillId(bill.getId());
      m.setUserId(userId);
      m.setLocationVerifiedUntil(verifiedUntil);
      members.save(m);
      audit(u, "堂食入桌", bill, "顾客加入当次用餐");
    } else {
      members
          .findByBillIdAndUserId(bill.getId(), userId)
          .orElseThrow()
          .setLocationVerifiedUntil(verifiedUntil);
    }
    return view(bill, userId, false);
  }

  public DiningLocationService.Challenge locationChallenge(Long tableId, Long userId) {
    operatingMode();
    actor(userId, 0);
    rateLimit(userId);
    if (tableId == null) throw error("请扫描有效餐桌二维码");
    var table = tables.findById(tableId).orElseThrow(() -> error("餐桌不存在"));
    if (table.getStatus() != 1 || table.getActiveDiningBillId() == null)
      throw error("餐桌尚未开台，请联系店员");
    var bill = locked(table.getActiveDiningBillId());
    if (!"OPEN".equals(bill.getState())) throw error("用餐已锁定，请联系店员");
    return location.challenge(userId, bill.getId());
  }

  private synchronized void rateLimit(Long userId) {
    long minute = System.currentTimeMillis() / 60000;
    String key = RestaurantContext.requireId() + ":" + userId;
    if (attempts.size() > 10000) attempts.entrySet().removeIf(e -> e.getValue().minute() < minute);
    if (attempts.size() > 20000) throw error("入桌请求较多，请稍后再试");
    Attempt a = attempts.get(key);
    int count = a != null && a.minute() == minute ? a.count() : 0;
    if (count >= 10) throw error("入桌尝试过于频繁，请一分钟后再试");
    attempts.put(key, new Attempt(minute, count + 1));
  }

  public Bill submit(Long billId, OrderDTO dto, Long userId) {
    return submitAs(billId, dto, userId, false);
  }

  public Bill submitForGuest(Long billId, OrderDTO dto, Long userId) {
    return submitAs(billId, dto, userId, true);
  }

  private Bill submitAs(Long billId, OrderDTO dto, Long userId, boolean merchant) {
    operatingMode();
    User u = actor(userId, merchant ? 1 : 0);
    DiningBill bill = locked(billId);
    if (!merchant) member(bill, userId);
    if (dto == null || dto.getRemark() != null && dto.getRemark().length() > 200)
      throw error("菜品或备注参数无效");
    String request = requestId(dto.getClientRequestId());
    String digest = fingerprint(dto);
    var retry = batches.retry(billId, userId, request);
    if (retry.isPresent()) {
      if (!retry.get().getRequestHash().equals(digest)) throw error("此请求编号已用于不同菜品，请刷新核对");
      return view(bill, userId, merchant);
    }
    if (!merchant
        && !location.valid(
            members.findByBillIdAndUserId(billId, userId).orElseThrow().getLocationVerifiedUntil()))
      throw error("到店定位验证已过期或尚未验证，请回本桌账单重新定位，也可联系店员代点");
    if (!"OPEN".equals(bill.getState())) throw error("本桌正在结账或已结束，不能继续加菜；如需加菜请联系店员解锁");
    var previous = batches.forBill(billId);
    if (previous.size() >= 100) throw error("本次用餐加菜批次过多，请联系店员处理");
    Orders priced = pricing.priceDiningItems(dto);
    if (previous.stream().mapToInt(b -> b.getLines().size()).sum() + priced.getItems().size() > 300)
      throw error("单次用餐明细已达到300行上限，请联系店员核对处理");
    DiningBatch batch = new DiningBatch();
    batch.setBill(bill);
    batch.setSubmittedBy(userId);
    batch.setClientRequestId(request);
    batch.setRequestHash(digest);
    batch.setBatchNumber(previous.size() + 1);
    batch.setRemark(dto.getRemark());
    for (OrderItem item : priced.getItems()) {
      DiningLine l = new DiningLine();
      l.setBatch(batch);
      l.setDishId(item.getDish().getId());
      l.setDishName(item.getDishName());
      l.setCategoryId(item.getCategoryIdSnapshot());
      l.setCategoryName(item.getCategoryNameSnapshot());
      l.setUnitPrice(BigDecimal.valueOf(item.getPrice()).setScale(2, RoundingMode.UNNECESSARY));
      l.setQuantity(item.getQuantity());
      if (item.getPackageSelections() != null)
        for (OrderItemOption o : item.getPackageSelections()) {
          DiningOption opt = new DiningOption();
          opt.setGroupId(o.getPackageGroupId());
          opt.setDishId(o.getSelectedDishId());
          opt.setGroupName(o.getGroupName());
          opt.setDishName(o.getSelectedDishName());
          opt.setAdditionalPrice(o.getAdditionalPrice());
          opt.setQuantity(o.getQuantity());
          l.getOptions().add(opt);
        }
      batch.getLines().add(l);
    }
    BigDecimal max = new BigDecimal("999999999999.99");
    if (batch.getLines().stream().anyMatch(l -> l.getUnitPrice().compareTo(max) > 0)
        || billTotal(bill).add(pendingTotal(bill)).add(total(batch)).compareTo(max) > 0)
      throw error("本次用餐金额超出系统处理范围，请联系店员处理");
    batches.saveAndFlush(batch);
    audit(
        u,
        merchant ? "堂食代点" : "堂食加菜",
        bill,
        "新增批次 #" + batch.getId() + "，第" + batch.getBatchNumber() + "批；金额 " + total(batch));
    return view(bill, userId, merchant);
  }

  private String fingerprint(OrderDTO d) {
    // 定长数字、长度前缀文本；不使用客户端价格或菜名。
    try (var bytes = new java.io.ByteArrayOutputStream();
        var out = new java.io.DataOutputStream(bytes)) {
      out.writeUTF(d.getRemark() == null ? "" : d.getRemark());
      if (d.getItems() == null || d.getItems().isEmpty() || d.getItems().size() > 100)
        throw error("每批必须包含1至100项菜品");
      for (var i : d.getItems()) {
        if (i == null || i.getDishId() == null || i.getQuantity() == null) throw error("菜品参数无效");
        out.writeLong(i.getDishId());
        out.writeInt(i.getQuantity());
        var opts =
            i.getPackageSelections() == null
                ? List.<com.restaurant.backend.dto.OrderItemOptionDTO>of()
                : i.getPackageSelections();
        if (opts.size() > 100) throw error("套餐选项过多");
        out.writeInt(opts.size());
        for (var o : opts) {
          if (o == null || o.getGroupId() == null || o.getOptionId() == null) throw error("套餐参数无效");
          out.writeLong(o.getGroupId());
          out.writeLong(o.getOptionId());
          out.writeInt(o.getQuantity() == null ? 1 : o.getQuantity());
        }
      }
      out.flush();
      return HexFormat.of()
          .formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
    } catch (java.io.IOException | NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public Bill checkout(Long id, Change c, Long userId, boolean merchant) {
    User u = actor(userId, merchant ? 1 : 0);
    DiningBill b = locked(id);
    if (!merchant) member(b, userId);
    if (!first(b, c, "checkout:" + userId)) return view(b, userId, merchant);
    if (!merchant
        && !location.valid(
            members.findByBillIdAndUserId(id, userId).orElseThrow().getLocationVerifiedUntil()))
      throw error("到店定位验证已过期，请重新定位或联系店员申请结账");
    if ("LOCKED".equals(b.getState())) return view(b, userId, merchant);
    if (!"OPEN".equals(b.getState())) throw error("账单不能申请结账");
    b.setState("LOCKED");
    audit(u, "堂食申请结账", b, "账单锁定，暂停加菜；应收 " + billTotal(b));
    return view(b, userId, merchant);
  }

  public Bill serve(Long id, Long batchId, Change c, Long userId) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    if (!first(b, c, "serve:" + batchId)) return view(b, userId, true);
    mutable(b);
    DiningBatch batch = batch(b, batchId);
    if ("MAKING".equals(batch.getState())
        && u.getStaffRole() == com.restaurant.backend.staff.StaffPermissions.Role.WAITER)
      throw error("后厨尚未确认出餐，请先等待出餐");
    if (!Set.of("MAKING", "READY", "SERVED").contains(batch.getState()))
      throw error("请先现场核对并接单，待确认或已拒绝批次不能制作上菜");
    if (!"SERVED".equals(batch.getState())) {
      batch.setState("SERVED");
      audit(u, "堂食完成批次", b, "批次 #" + batchId + " 已完成制作/上菜");
    }
    return view(b, userId, true);
  }

  public Bill returnLine(Long id, Long batchId, Long lineId, Change c, Long userId) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    String why = reason(c);
    if (c.quantity() == null || c.quantity() <= 0) throw error("退菜数量必须是正整数");
    if (!first(b, c, "return:" + batchId + ":" + lineId + ":" + c.quantity() + ":" + why))
      return view(b, userId, true);
    mutable(b);
    DiningBatch batch = batch(b, batchId);
    if (!Set.of("MAKING", "READY", "SERVED").contains(batch.getState()))
      throw error("待确认批次请整批拒绝，不可退菜");
    DiningLine line =
        batch.getLines().stream()
            .filter(l -> l.getId().equals(lineId))
            .findFirst()
            .orElseThrow(() -> error("菜品明细不存在"));
    if (c.quantity() > line.getQuantity() - line.getReturnedQuantity()) throw error("退菜数量超出可退份数");
    line.setReturnedQuantity(line.getReturnedQuantity() + c.quantity());
    if (batch.getLines().stream().allMatch(l -> l.getQuantity().equals(l.getReturnedQuantity())))
      batch.setState("VOID");
    audit(u, "堂食退菜", b, "批次 #" + batchId + "，明细 #" + lineId + "，退 " + c.quantity() + "份；原因：" + why);
    return view(b, userId, true);
  }

  public Bill reopen(Long id, Change c, Long userId) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    String why = reason(c);
    if (!first(b, c, "reopen:" + why)) return view(b, userId, true);
    if (!"LOCKED".equals(b.getState())) throw error("仅申请结账中的账单可以解除锁定");
    b.setState("OPEN");
    audit(u, "堂食解除结账", b, "恢复加菜；原因：" + why);
    return view(b, userId, true);
  }

  public Bill receive(Long id, Change c, Long userId) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    if (c == null
        || c.expectedTotal() == null
        || c.expectedTotal().scale() > 2
        || c.expectedTotal().signum() < 0) throw error("请核对应收金额");
    if (!Set.of("CASH", "WECHAT_OFFLINE", "ALIPAY_OFFLINE", "NO_CHARGE")
        .contains(c.paymentMethod() == null ? "" : c.paymentMethod())) throw error("请选择线下收款方式");
    if (!first(b, c, "receive:" + c.expectedTotal().toPlainString() + ":" + c.paymentMethod()))
      return view(b, userId, true);
    if (!"LOCKED".equals(b.getState())) throw error("请先申请结账并核对总额");
    if (batches.forBill(id).stream()
        .anyMatch(batch -> Set.of("PENDING", "MAKING", "READY").contains(batch.getState())))
      throw error("仍有待确认或制作中批次，请先核对接单、拒绝或完成上菜");
    BigDecimal due = billTotal(b);
    if (due.compareTo(c.expectedTotal()) != 0) throw error("账单金额已变化，请刷新并重新确认");
    if ((due.signum() == 0) != c.paymentMethod().equals("NO_CHARGE"))
      throw error("零元账单请选择无需收款，非零账单请选择实际线下收款方式");
    b.setState("SETTLED");
    b.setPaidAmount(due);
    b.setPaymentMethod(c.paymentMethod());
    b.setReceiptRequestId(c.clientRequestId());
    b.setSettledAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    audit(u, "堂食确认收款", b, "店员确认线下已收款 " + due + "，方式 " + c.paymentMethod() + "；本操作不触发在线扣款");
    return view(b, userId, true);
  }

  public Bill close(Long id, Change c, Long userId, boolean cancel) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    String why = cancel ? reason(c) : "用餐结束";
    if (!first(b, c, (cancel ? "cancel:" : "close:") + why)) return view(b, userId, true);
    if (cancel) {
      mutable(b);
      if (batches.forBill(id).stream().anyMatch(batch -> "PENDING".equals(batch.getState())))
        throw error("请先处理所有待确认批次");
      if (billTotal(b).signum() != 0) throw error("账单仍有应收菜品，请先退菜或结账");
      b.setState("CANCELED");
    } else {
      if (!"SETTLED".equals(b.getState())) throw error("请先确认收款，不能直接结束未结账用餐");
      b.setState("CLOSED");
    }
    RestaurantTable t = tables.locked(b.getTableId()).orElseThrow(() -> error("餐桌不存在"));
    if (!Objects.equals(t.getActiveDiningBillId(), b.getId()))
      throw error("餐桌与账单状态不一致，请联系管理员核查，不能释放其他用餐");
    t.setActiveDiningBillId(null);
    tables.save(t);
    b.setClosedAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    audit(u, cancel ? "堂食取消开台" : "堂食结束用餐", b, why + "；餐桌已释放");
    return view(b, userId, true);
  }

  private DiningBatch batch(DiningBill b, Long id) {
    return batches.forBill(b.getId()).stream()
        .filter(x -> x.getId().equals(id))
        .findFirst()
        .orElseThrow(() -> error("批次不存在"));
  }

  static BigDecimal total(DiningBatch b) {
    return b.getLines().stream()
        .map(DiningLine::netTotal)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2);
  }

  public BigDecimal billTotal(DiningBill bill) {
    return batches.forBill(bill.getId()).stream()
        .filter(b -> Set.of("MAKING", "READY", "SERVED", "VOID").contains(b.getState()))
        .map(DiningService::total)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2);
  }

  private BigDecimal pendingTotal(DiningBill bill) {
    return batches.forBill(bill.getId()).stream()
        .filter(b -> "PENDING".equals(b.getState()))
        .map(DiningService::total)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(2);
  }

  public Bill review(Long id, Long batchId, Change c, Long userId, boolean accept) {
    User u = actor(userId, 1);
    DiningBill b = locked(id);
    String why = accept ? "已向顾客核对菜品、数量及备注" : reason(c);
    if (!first(b, c, (accept ? "accept:" : "reject:") + batchId + ":" + why))
      return view(b, userId, true);
    mutable(b);
    DiningBatch batch = batch(b, batchId);
    if (!"PENDING".equals(batch.getState())) throw error("该批次已处理，请刷新核对");
    batch.setState(accept ? "MAKING" : "REJECTED");
    if (accept) batch.setConfirmedAt(LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    if (!accept) batch.setRejectionReason(why);
    audit(u, accept ? "堂食核对接单" : "堂食拒绝批次", b, "批次 #" + batchId + "；" + why);
    return view(b, userId, true);
  }

  private Bill view(DiningBill b, Long userId, boolean merchant) {
    var rows =
        batches.forBill(b.getId()).stream()
            .map(
                batch ->
                    new Batch(
                        batch.getId(),
                        batch.getBatchNumber(),
                        batch.getState(),
                        batch.getSubmittedAt(),
                        batch.getSubmittedBy().equals(userId),
                        batch.getRemark(),
                        batch.getRejectionReason(),
                        total(batch),
                        batch.getLines().stream()
                            .map(
                                l ->
                                    new Line(
                                        l.getId(),
                                        l.getDishId(),
                                        l.getDishName(),
                                        l.getUnitPrice(),
                                        l.getQuantity(),
                                        l.getReturnedQuantity(),
                                        l.netTotal(),
                                        optionSummary(l)))
                            .toList()))
            .toList();
    BigDecimal due = billTotal(b);
    return new Bill(
        b.getId(),
        b.getTableId(),
        b.getTableCode(),
        b.getState(),
        null,
        b.getOpenedAt(),
        b.getSettledAt(),
        due,
        pendingTotal(b),
        b.getPaidAmount(),
        b.getPaymentMethod(),
        !merchant
            && !location.valid(
                members
                    .findByBillIdAndUserId(b.getId(), userId)
                    .map(DiningMember::getLocationVerifiedUntil)
                    .orElse(null)),
        rows);
  }

  @Transactional(readOnly = true)
  public Bill detail(Long id, Long userId, boolean merchant) {
    actor(userId, merchant ? 1 : 0);
    DiningBill b = bills.findById(id).orElseThrow(() -> error("账单不存在"));
    if (!merchant) member(b, userId);
    return view(b, userId, merchant);
  }

  @Transactional(readOnly = true)
  public List<BillSummary> mine(Long userId) {
    actor(userId, 0);
    return summaries(bills.mine(userId, org.springframework.data.domain.PageRequest.of(0, 50)));
  }

  private String optionSummary(DiningLine line) {
    String full =
        line.getOptions().stream()
            .map(o -> o.getGroupName() + "：" + o.getDishName() + " ×" + o.getQuantity())
            .collect(java.util.stream.Collectors.joining("；"));
    return full.length() > 500 ? full.substring(0, 500) + "…请店员核对完整搭配" : full;
  }

  public record BillSummary(
      Long id,
      Long tableId,
      String tableCode,
      String state,
      LocalDateTime openedAt,
      LocalDateTime settledAt,
      BigDecimal total,
      BigDecimal paidAmount,
      BigDecimal pendingTotal,
      long batchCount) {}

  public record Sum(Long id, BigDecimal total, BigDecimal pending, Long count) {}

  public List<BillSummary> summaries(List<DiningBill> list) {
    if (list.isEmpty()) return List.of();
    var sums =
        em.createQuery(
                "select new com.restaurant.backend.dining.DiningService$Sum(l.batch.bill.id,sum(case when l.batch.state in ('MAKING','READY','SERVED','VOID') then l.unitPrice*(l.quantity-l.returnedQuantity) else 0 end),sum(case when l.batch.state='PENDING' then l.unitPrice*(l.quantity-l.returnedQuantity) else 0 end),count(distinct l.batch.id)) from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.id in :ids group by l.batch.bill.id",
                Sum.class)
            .setParameter("r", RestaurantContext.requireId())
            .setParameter("ids", list.stream().map(DiningBill::getId).toList())
            .getResultList();
    Map<Long, Sum> byId = new HashMap<>();
    sums.forEach(s -> byId.put(s.id(), s));
    return list.stream()
        .map(
            b -> {
              var s = byId.get(b.getId());
              return new BillSummary(
                  b.getId(),
                  b.getTableId(),
                  b.getTableCode(),
                  b.getState(),
                  b.getOpenedAt(),
                  b.getSettledAt(),
                  s == null ? BigDecimal.ZERO : s.total(),
                  b.getPaidAmount(),
                  s == null ? BigDecimal.ZERO : s.pending(),
                  s == null ? 0 : s.count());
            })
        .toList();
  }

  @Transactional(readOnly = true)
  public Map<String, Object> board(Long userId) {
    actor(userId, 1);
    var tableRows =
        tables.findAllByOrderByIdAsc().stream()
            .map(
                t ->
                    new Table(
                        t.getId(),
                        t.getTableCode(),
                        t.getTableName(),
                        t.getStatus(),
                        t.getActiveDiningBillId()))
            .toList();
    return Map.of("tables", tableRows, "bills", summaries(bills.active()));
  }
}
