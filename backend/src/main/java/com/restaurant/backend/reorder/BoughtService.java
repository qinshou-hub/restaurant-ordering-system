package com.restaurant.backend.reorder;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.DishRepository;
import com.restaurant.backend.service.DishPackageService;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BoughtService {
  private final BoughtRepository history;
  private final DishRepository dishes;
  private final DishPackageService packages;
  private final com.restaurant.backend.dining.DiningHistory dining;

  public BoughtService(
      BoughtRepository history,
      DishRepository dishes,
      DishPackageService packages,
      com.restaurant.backend.dining.DiningHistory dining) {
    this.history = history;
    this.dishes = dishes;
    this.packages = packages;
    this.dining = dining;
  }

  public BoughtVO history(Long userId) {
    var latest = history.latest(userId);
    var grouped = new HashMap<Long, BoughtRepository.Count>();
    java.util.stream.Stream.concat(history.counts(userId).stream(), dining.counts(userId).stream())
        .forEach(
            c ->
                grouped.merge(
                    c.dishId(),
                    c,
                    (a, b) ->
                        new BoughtRepository.Count(
                            a.dishId(),
                            a.boughtCount() + b.boughtCount(),
                            a.lastTime().isAfter(b.lastTime()) ? a.lastTime() : b.lastTime())));
    var counts =
        grouped.values().stream()
            .sorted(Comparator.comparing(BoughtRepository.Count::lastTime).reversed())
            .limit(30)
            .toList();
    Map<Long, Dish> current = current(counts.stream().map(BoughtRepository.Count::dishId).toList());
    List<BoughtVO.Dish> bought = new ArrayList<>();
    for (var count : counts) {
      Dish dish = current.get(count.dishId());
      if (dish == null) continue;
      String reason = unavailable(dish);
      if (reason.isEmpty() && dish.getDishType() == DishType.PACKAGE) {
        try {
          packages.getPackageSelection(dish.getId());
        } catch (BusinessException error) {
          reason = "套餐暂不可选";
        }
      }
      bought.add(
          new BoughtVO.Dish(
              dish.getId(),
              dish.getName(),
              price(dish.getPrice()),
              dish.getImageUrl(),
              dish.getDishType() == DishType.PACKAGE ? "PACKAGE" : "NORMAL",
              count.boughtCount(),
              reason.isEmpty(),
              reason));
    }
    var diningLatest = dining.latest(userId);
    BoughtVO.Preview preview;
    try {
      preview =
          diningLatest != null
                  && (latest == null || diningLatest.getSettledAt().isAfter(latest.createTime()))
              ? diningPreview(userId, diningLatest.getId())
              : latest == null ? null : build(latest);
    } catch (BusinessException e) {
      // 超大用餐仍应展示买过的菜品；仅省略无法整单回填的快捷卡片。
      if (!"历史订单明细过多，请手动选购".equals(e.getMessage())) throw e;
      preview = null;
    }
    return new BoughtVO(preview, bought);
  }

  public BoughtVO.Preview preview(Long userId, Long orderId) {
    if (orderId == null || orderId <= 0) throw new BusinessException("订单不存在或不可再次购买");
    var order = history.owned(userId, orderId);
    if (order == null) throw new BusinessException("订单不存在或不可再次购买");
    return build(order);
  }

  /** 只生成可回填草稿；不写订单，不使用历史价格下单，也不替换失效套餐选项。 */
  private BoughtVO.Preview build(BoughtRepository.Summary order) {
    var oldLines = history.lines(order.id());
    var oldOptions = history.options(order.id());
    return build(order, oldLines, oldOptions);
  }

  public BoughtVO.Preview diningPreview(Long userId, Long billId) {
    var bill = dining.owned(billId, userId);
    if (bill == null) throw new BusinessException("已结清的本人堂食记录不存在");
    var lines = dining.lines(billId, userId);
    var oldLines =
        lines.stream()
            .map(
                l ->
                    new BoughtRepository.Line(
                        l.getId(),
                        l.getDishId(),
                        l.getDishName(),
                        l.getUnitPrice().doubleValue(),
                        l.getQuantity() - l.getReturnedQuantity()))
            .toList();
    var options = new ArrayList<BoughtRepository.Option>();
    for (var line : lines)
      for (var option : line.getOptions())
        options.add(
            new BoughtRepository.Option(
                line.getId(),
                option.getGroupId(),
                option.getDishId(),
                option.getGroupName(),
                option.getDishName(),
                option.getAdditionalPrice(),
                option.getQuantity()));
    BigDecimal total =
        lines.stream()
            .map(com.restaurant.backend.dining.DiningLine::netTotal)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    return build(
            new BoughtRepository.Summary(billId, bill.getSettledAt(), total.doubleValue()),
            oldLines,
            options)
        .asDining();
  }

  private BoughtVO.Preview build(
      BoughtRepository.Summary order,
      List<BoughtRepository.Line> oldLines,
      List<BoughtRepository.Option> oldOptions) {
    if (oldLines.size() > 100 || oldOptions.size() > 1000)
      throw new BusinessException("历史订单明细过多，请手动选购");
    Map<Long, Dish> current =
        current(
            oldLines.stream()
                .map(BoughtRepository.Line::dishId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
    var byItem =
        oldOptions.stream().collect(Collectors.groupingBy(BoughtRepository.Option::itemId));
    Map<Long, com.restaurant.backend.dto.PackageSelectionVO> packageCache = new HashMap<>();
    List<BoughtVO.Line> lines = new ArrayList<>();
    List<String> changes = new ArrayList<>();
    if (oldLines.isEmpty()) changes.add("历史订单缺少商品明细，请手动选购");
    BigDecimal total = BigDecimal.ZERO;
    for (var old : oldLines) {
      Dish dish = old.dishId() == null ? null : current.get(old.dishId());
      String reason = unavailable(dish);
      var options = byItem.getOrDefault(old.id(), List.of());
      boolean isPackage = dish != null && dish.getDishType() == DishType.PACKAGE;
      String name = dish == null ? old.name() : dish.getName();
      BigDecimal unit = dish == null ? null : price(dish.getPrice());
      List<BoughtVO.Selection> selections = new ArrayList<>();
      if (old.quantity() == null || old.quantity() <= 0 || old.quantity() > 99)
        reason = "历史数量无效，请重新选择";
      if (reason.isEmpty() && (isPackage || !options.isEmpty())) {
        if (!isPackage || options.isEmpty()) reason = "商品类型或套餐搭配已变化，请重新选择";
        else {
          try {
            var config = packageCache.computeIfAbsent(dish.getId(), packages::getPackageSelection);
            Map<Long, Integer> quantities = new HashMap<>();
            Set<Long> optionIds = new HashSet<>();
            for (var oldOption : options) {
              var group =
                  config.getGroups().stream()
                      .filter(g -> g.getId().equals(oldOption.groupId()))
                      .findFirst()
                      .orElseThrow(() -> new BusinessException("套餐分组已变更"));
              var matches =
                  group.getOptions().stream()
                      .filter(o -> o.getDishId().equals(oldOption.dishId()))
                      .toList();
              if (matches.size() != 1) throw new BusinessException("原搭配已下架或移除");
              var option = matches.getFirst();
              int count = oldOption.quantity() == null ? 1 : oldOption.quantity();
              if (count <= 0 || count > 10 || !optionIds.add(option.getId()))
                throw new BusinessException("套餐选择数量已变化");
              quantities.merge(group.getId(), count, Integer::sum);
              selections.add(
                  new BoughtVO.Selection(
                      group.getId(),
                      group.getName(),
                      option.getId(),
                      option.getDishId(),
                      option.getDishName(),
                      option.getImageUrl(),
                      option.getAdditionalPrice(),
                      option.getSortOrder(),
                      count));
              unit = unit.add(option.getAdditionalPrice().multiply(BigDecimal.valueOf(count)));
              if (!Objects.equals(oldOption.name(), option.getDishName())
                  || !Objects.equals(oldOption.groupName(), group.getName())
                  || oldOption.additionalPrice() == null
                  || oldOption.additionalPrice().compareTo(option.getAdditionalPrice()) != 0)
                changes.add(old.name() + "：套餐选项名称或加价已变化，请核对当前搭配");
            }
            for (var group : config.getGroups())
              if (!Objects.equals(quantities.get(group.getId()), group.getRequiredQuantity()))
                throw new BusinessException("套餐必选分组或数量已变化");
          } catch (BusinessException error) {
            reason = "套餐搭配已失效，请重新选择：" + error.getMessage();
            selections.clear();
          }
        }
      }
      boolean available = reason.isEmpty();
      BigDecimal previous = price(old.price());
      if (!available) {
        changes.add(old.name() + "：" + reason + "，本次不加入");
        unit = null;
      } else {
        if (!Objects.equals(old.name(), name)) changes.add(old.name() + "：现名为“" + name + "”");
        if (previous == null || previous.compareTo(unit) != 0)
          changes.add(
              old.name() + "：单价由" + (previous == null ? "历史金额缺失" : "¥" + previous) + "变为¥" + unit);
        total = total.add(unit.multiply(BigDecimal.valueOf(old.quantity())));
      }
      lines.add(
          new BoughtVO.Line(
              old.id(),
              old.dishId(),
              old.name(),
              name,
              dish == null ? null : dish.getImageUrl(),
              isPackage ? "PACKAGE" : "NORMAL",
              old.quantity(),
              previous,
              unit,
              available,
              reason,
              selections));
    }
    return new BoughtVO.Preview(
        order.id(),
        order.createTime(),
        price(order.total()),
        total,
        lines,
        changes.stream().distinct().toList());
  }

  private Map<Long, Dish> current(List<Long> ids) {
    return ids.isEmpty()
        ? Map.of()
        : dishes.findAllById(ids).stream().collect(Collectors.toMap(Dish::getId, d -> d));
  }

  private String unavailable(Dish dish) {
    if (dish == null) return "菜品已移除";
    if (!Integer.valueOf(1).equals(dish.getStatus())) return "菜品已下架或暂停售卖";
    if (dish.getCategory() == null || !Integer.valueOf(1).equals(dish.getCategory().getStatus()))
      return "所属分类已停用";
    if (price(dish.getPrice()) == null) return "当前价格无效";
    return "";
  }

  private BigDecimal price(Double value) {
    return value == null || !Double.isFinite(value) || value <= 0
        ? null
        : BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP);
  }
}
