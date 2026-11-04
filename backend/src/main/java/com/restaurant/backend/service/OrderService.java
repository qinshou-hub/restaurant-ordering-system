package com.restaurant.backend.service;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.common.OrderStatus;
import com.restaurant.backend.common.OrderType;
import com.restaurant.backend.config.DevelopmentFeatures;
import com.restaurant.backend.dto.OrderDTO;
import com.restaurant.backend.dto.OrderItemDTO;
import com.restaurant.backend.dto.OrderItemOptionDTO;
import com.restaurant.backend.dto.OrderStatisticsVO;
import com.restaurant.backend.dto.OrderVO;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.entity.DishPackageGroup;
import com.restaurant.backend.entity.DishPackageOption;
import com.restaurant.backend.entity.OrderItem;
import com.restaurant.backend.entity.OrderItemOption;
import com.restaurant.backend.entity.Orders;
import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.DishPackageGroupRepository;
import com.restaurant.backend.repository.DishPackageOptionRepository;
import com.restaurant.backend.repository.DishRepository;
import com.restaurant.backend.repository.OrdersRepository;
import com.restaurant.backend.repository.RestaurantTableRepository;
import com.restaurant.backend.repository.UserRepository;
import com.restaurant.backend.util.Money;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class OrderService {
  @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager entityManager;

  private static final int MAX_ORDER_ITEMS = 100;
  private static final int MAX_ITEM_QUANTITY = 99;
  private static final int MAX_CLIENT_REQUEST_ID_LENGTH = 64;

  private final OrdersRepository ordersRepository;

  private final DishRepository dishRepository;

  private final DishPackageGroupRepository packageGroupRepository;

  private final DishPackageOptionRepository packageOptionRepository;

  // 商家配置（使用桌号模式/订单号模式）
  private final RestaurantConfigService restaurantConfigService;

  // 用户
  private final UserRepository userRepository;

  /** 餐桌数据。 */
  private final RestaurantTableRepository restaurantTableRepository;

  private final DevelopmentFeatures developmentFeatures;

  public OrderService(
      OrdersRepository orderRepository,
      DishRepository dishRepository,
      DishPackageGroupRepository packageGroupRepository,
      DishPackageOptionRepository packageOptionRepository,
      RestaurantConfigService restaurantConfigService,
      UserRepository userRepository,
      RestaurantTableRepository restaurantTableRepository,
      DevelopmentFeatures developmentFeatures) {

    this.ordersRepository = orderRepository;

    this.dishRepository = dishRepository;

    this.packageGroupRepository = packageGroupRepository;

    this.packageOptionRepository = packageOptionRepository;

    this.restaurantConfigService = restaurantConfigService;

    this.userRepository = userRepository;

    this.restaurantTableRepository = restaurantTableRepository;
    this.developmentFeatures = developmentFeatures;
  }

  // 创建订单
  @Transactional
  public OrderVO createOrder(OrderDTO dto, Long userId) {
    // 与管理员切换模式/停用使用同一行锁，防止检查未完成订单后又插入新订单。
    var restaurant =
        entityManager.find(
            com.restaurant.backend.entity.Restaurant.class,
            com.restaurant.backend.restaurant.RestaurantContext.requireId(),
            jakarta.persistence.LockModeType.PESSIMISTIC_READ);
    if (restaurant == null || !Integer.valueOf(1).equals(restaurant.getStatus()))
      throw new BusinessException("餐厅不存在或已停用");

    String clientRequestId = validateClientRequestId(dto);

    // 用户
    if (userId == null) {

      throw new BusinessException("登录信息无效");
    }

    User user =
        userRepository
            .findByIdForOrderCreation(userId)
            .orElseThrow(() -> new BusinessException("用户不存在"));

    Orders existingOrder =
        ordersRepository.findByUser_IdAndClientRequestId(userId, clientRequestId).orElse(null);
    if (existingOrder != null) {
      return convertVO(existingOrder);
    }

    // 已成功的请求原样返回；只有新订单才校验当前菜单与餐厅设置。
    validateOrderType(dto);
    validateRestaurantMode(dto);
    if (Integer.valueOf(0).equals(restaurantConfigService.getOrderMode())
        && dto.getOrderType() == OrderType.TABLE)
      throw new BusinessException("请加入当次用餐账单后提交菜品，旧下单入口不再创建新桌号订单");
    if (dto.getRemark() != null && dto.getRemark().length() > 200) {
      throw new BusinessException("订单备注不能超过200个字符");
    }

    Orders order = new Orders();

    order.setUser(user);
    order.setClientRequestId(clientRequestId);

    // 订单类型
    order.setOrderType(dto.getOrderType());

    /*
     * 根据订单类型绑定餐桌或生成取餐号。
     */
    if (dto.getOrderType() == OrderType.TABLE) {

      /*
       * 必须从数据库取得真实且已启用的餐桌。
       * 不能直接相信前端传来的字符串。
       */
      RestaurantTable restaurantTable = resolveAvailableTable(dto);

      order.setRestaurantTable(restaurantTable);

      /*
       * 保存下单时的餐桌编号快照。
       */
      order.setTableCode(restaurantTable.getTableCode());

      /*
       * 新版堂食订单不再把桌号存进order_code。
       */
      order.setOrderCode(null);

    } else {

      /*
       * 取餐订单不关联餐桌。
       */
      order.setRestaurantTable(null);

      order.setTableCode(null);

      /*
       * 取餐号继续由后端生成。
       */
      order.setOrderCode(null);
    }

    // 默认待支付
    order.setStatus(OrderStatus.WAIT_PAY);

    order.setRemark(dto.getRemark());

    priceItems(dto, order);

    Orders save = ordersRepository.saveAndFlush(order);
    // 主键唯一；不同顾客同时下单时也不会生成相同取餐号，号码允许有间隔。
    if (dto.getOrderType() == OrderType.PICKUP) {
      String code = String.format(Locale.ROOT, "T%03d", save.getId());
      // 兼容曾人工修改或使用旧算法生成的历史编号，不覆盖历史订单。
      if (ordersRepository.existsByOrderCode(code)) code += "-" + save.getId();
      if (ordersRepository.existsByOrderCode(code)) {
        throw new BusinessException("历史取餐号冲突，请联系管理员核对");
      }
      save.setOrderCode(code);
    }

    return convertVO(save);
  }

  /** 堂食与取餐共享当前菜单、套餐校验和金额快照，不在此方法持久化旧订单。 */
  @Transactional
  public Orders priceDiningItems(OrderDTO dto) {
    if (dto == null) throw new BusinessException("菜品参数不能为空");
    Orders draft = new Orders();
    priceItems(dto, draft);
    return draft;
  }

  private void priceItems(OrderDTO dto, Orders order) {
    List<OrderItemDTO> requestedItems = validateOrderItems(dto);

    List<Long> requestedDishIds =
        requestedItems.stream().map(OrderItemDTO::getDishId).distinct().toList();

    /*
     * 只查询当前真正可售的菜品：
     * 菜品上架 AND 分类启用。
     *
     * 返回数量不一致时统一按不可售处理，
     * 不向顾客区分不存在、下架或分类停用。
     */
    List<Dish> availableDishes = dishRepository.findAvailableForOrderByIdIn(requestedDishIds);

    if (availableDishes.size() != requestedDishIds.size()) {

      throw new BusinessException("订单中包含不存在或已下架的菜品，请刷新菜单后重试");
    }

    Map<Long, Dish> dishById = new HashMap<>();

    for (Dish dish : availableDishes) {

      dishById.put(dish.getId(), dish);
    }

    BigDecimal total = BigDecimal.ZERO;

    var items = new ArrayList<OrderItem>();

    for (OrderItemDTO itemDTO : requestedItems) {

      Dish dish = dishById.get(itemDTO.getDishId());

      OrderItem item = new OrderItem();

      item.setOrders(order);

      item.setDish(dish);

      // 保存订单快照

      item.setDishName(dish.getName());
      item.setCategoryIdSnapshot(dish.getCategory().getId());
      item.setCategoryNameSnapshot(dish.getCategory().getName());

      BigDecimal unitPrice = Money.positivePrice(dish.getPrice());

      if (dish.getDishType() == DishType.PACKAGE) {
        List<OrderItemOption> snapshots = buildPackageSnapshots(itemDTO, dish, item);
        item.setPackageSelections(snapshots);
        for (OrderItemOption snapshot : snapshots) {
          unitPrice =
              unitPrice.add(
                  snapshot
                      .getAdditionalPrice()
                      .multiply(BigDecimal.valueOf(snapshot.getQuantity())));
        }
      } else if (itemDTO.getPackageSelections() != null
          && !itemDTO.getPackageSelections().isEmpty()) {
        throw new BusinessException("普通菜品不能提交套餐选项");
      }

      item.setPrice(unitPrice.doubleValue());

      item.setQuantity(itemDTO.getQuantity());

      total = total.add(unitPrice.multiply(BigDecimal.valueOf(itemDTO.getQuantity())));

      items.add(item);
    }

    order.setTotalPrice(total.doubleValue());

    order.setItems(items);
  }

  /**
   * 校验前端提交的购物车结构。
   *
   * <p>前端价格和菜名不会参与计算； 后端只接收菜品ID和正整数数量。
   */
  private List<OrderItemDTO> validateOrderItems(OrderDTO dto) {

    List<OrderItemDTO> items = dto.getItems();

    if (items == null || items.isEmpty()) {

      throw new BusinessException("订单中没有菜品");
    }

    if (items.size() > MAX_ORDER_ITEMS) {
      throw new BusinessException("订单菜品种类不能超过100项");
    }

    for (OrderItemDTO item : items) {

      if (item == null || item.getDishId() == null) {

        throw new BusinessException("订单菜品ID不能为空");
      }

      Integer quantity = item.getQuantity();

      if (quantity == null || quantity <= 0 || quantity > MAX_ITEM_QUANTITY) {

        throw new BusinessException("菜品数量必须在1至99之间");
      }

      if (item.getPackageSelections() != null) {
        if (item.getPackageSelections().size() > 100) {
          throw new BusinessException("套餐选项不能超过100项");
        }
        for (OrderItemOptionDTO selection : item.getPackageSelections()) {
          if (selection == null
              || selection.getGroupId() == null
              || selection.getOptionId() == null) {
            throw new BusinessException("套餐选项参数无效");
          }
          Integer selectionQuantity = selection.getQuantity();
          if (selectionQuantity != null && (selectionQuantity <= 0 || selectionQuantity > 10)) {
            throw new BusinessException("套餐选项数量必须在1至10之间");
          }
        }
      }

      // 同一套餐的不同搭配允许分别出现在购物车中。

    }

    return items;
  }

  private String validateClientRequestId(OrderDTO dto) {
    if (dto == null) {
      throw new BusinessException("订单参数不能为空");
    }
    String requestId = dto.getClientRequestId();
    if (requestId == null || requestId.isBlank()) {
      throw new BusinessException("订单请求编号不能为空，请刷新后重试");
    }
    requestId = requestId.trim();
    if (requestId.length() > MAX_CLIENT_REQUEST_ID_LENGTH
        || !requestId.matches("^[A-Za-z0-9_-]+$")) {
      throw new BusinessException("订单请求编号格式不正确，请刷新后重试");
    }
    return requestId;
  }

  private List<OrderItemOption> buildPackageSnapshots(
      OrderItemDTO itemDTO, Dish packageDish, OrderItem orderItem) {
    List<DishPackageGroup> groups =
        packageGroupRepository.findByPackageDish_IdAndStatusOrderBySortOrderAscIdAsc(
            packageDish.getId(), 1);
    List<OrderItemOptionDTO> requested = itemDTO.getPackageSelections();
    if (groups.isEmpty() || requested == null || requested.isEmpty()) {
      throw new BusinessException("套餐选择不完整，请重新选择");
    }
    List<Long> groupIds = groups.stream().map(DishPackageGroup::getId).toList();
    Map<Long, Integer> requiredQuantityByGroup = new HashMap<>();
    for (DishPackageGroup group : groups) {
      requiredQuantityByGroup.put(group.getId(), group.getRequiredQuantity());
    }
    Map<Long, DishPackageOption> availableById = new HashMap<>();
    for (DishPackageOption option : packageOptionRepository.findAvailableByGroupIds(groupIds)) {
      availableById.put(option.getId(), option);
    }
    Set<Long> selectedOptionIds = new HashSet<>();
    Map<Long, Integer> selectedQuantityByGroup = new HashMap<>();
    List<OrderItemOption> snapshots = new ArrayList<>();
    for (OrderItemOptionDTO selection : requested) {
      DishPackageOption option = availableById.get(selection.getOptionId());
      if (option == null
          || !option.getGroup().getId().equals(selection.getGroupId())
          || !selectedOptionIds.add(selection.getOptionId())) {
        throw new BusinessException("套餐选项已变更，请刷新后重新选择");
      }
      int selectionQuantity = selection.getQuantity() == null ? 1 : selection.getQuantity();
      if (selectionQuantity <= 0 || selectionQuantity > 10) {
        throw new BusinessException("套餐选项数量必须在1至10之间");
      }
      int selectedGroupQuantity =
          selectedQuantityByGroup.merge(selection.getGroupId(), selectionQuantity, Integer::sum);
      Integer requiredGroupQuantity = requiredQuantityByGroup.get(selection.getGroupId());
      if (requiredGroupQuantity == null || selectedGroupQuantity > requiredGroupQuantity) {
        throw new BusinessException("套餐选择数量不正确，请重新选择");
      }
      OrderItemOption snapshot = new OrderItemOption();
      snapshot.setOrderItem(orderItem);
      snapshot.setPackageGroupId(option.getGroup().getId());
      snapshot.setSelectedDishId(option.getOptionDish().getId());
      snapshot.setGroupName(option.getGroup().getName());
      snapshot.setSelectedDishName(option.getOptionDish().getName());
      snapshot.setAdditionalPrice(option.getAdditionalPrice());
      snapshot.setQuantity(selectionQuantity);
      snapshot.setSortOrder(option.getGroup().getSortOrder());
      snapshots.add(snapshot);
    }
    for (DishPackageGroup group : groups) {
      if (!group
          .getRequiredQuantity()
          .equals(selectedQuantityByGroup.getOrDefault(group.getId(), 0))) {
        throw new BusinessException("套餐选择不完整，请重新选择");
      }
    }
    snapshots.sort(
        (left, right) -> {
          int groupOrder = Integer.compare(left.getSortOrder(), right.getSortOrder());
          return groupOrder != 0
              ? groupOrder
              : Long.compare(left.getSelectedDishId(), right.getSelectedDishId());
        });
    return snapshots;
  }

  // 查询全部订单（时间倒序）
  public List<OrderVO> getAllOrders() {

    return ordersRepository.findAllByOrderByCreateTimeDesc().stream().map(this::convertVO).toList();
  }

  // 商家查看订单（时间倒序）
  public List<OrderVO> getManageOrders() {
    return getAllOrders();
  }

  // 商家查看待处理订单（时间倒序）
  public List<OrderVO> getWaitOrders() {

    return ordersRepository.findByStatusOrderByCreateTimeDesc(OrderStatus.PAID).stream()
        .map(this::convertVO)
        .toList();
  }

  // 商家查看制作中订单（时间倒序）
  public List<OrderVO> getMakingOrders() {

    return ordersRepository.findByStatusOrderByCreateTimeDesc(OrderStatus.MAKING).stream()
        .map(this::convertVO)
        .toList();
  }

  // 商家查看完成订单（时间倒序）
  public List<OrderVO> getFinishedOrders() {

    return ordersRepository.findByStatusOrderByCreateTimeDesc(OrderStatus.FINISHED).stream()
        .map(this::convertVO)
        .toList();
  }

  // 商家查看取消订单（时间倒序）
  public List<OrderVO> getCancelOrders() {

    return ordersRepository.findByStatusOrderByCreateTimeDesc(OrderStatus.CANCEL).stream()
        .map(this::convertVO)
        .toList();
  }

  // 商家订单统计
  public OrderStatisticsVO getOrderStatistics() {

    OrderStatisticsVO vo = new OrderStatisticsVO();

    // 全部订单
    vo.setTotal(ordersRepository.count());

    // 待支付
    vo.setWaitPay(ordersRepository.countByStatus(OrderStatus.WAIT_PAY));

    // 已支付
    vo.setPaid(ordersRepository.countByStatus(OrderStatus.PAID));

    // 制作中
    vo.setMaking(ordersRepository.countByStatus(OrderStatus.MAKING));

    // 完成
    vo.setFinished(ordersRepository.countByStatus(OrderStatus.FINISHED));

    // 取消
    vo.setCancel(ordersRepository.countByStatus(OrderStatus.CANCEL));

    return vo;
  }

  // 根据状态查询
  public List<OrderVO> getOrdersByStatus(Integer status) {

    return ordersRepository.findByStatus(status).stream().map(this::convertVO).toList();
  }

  // 根据id查询
  public OrderVO getOrderById(Long id) {
    Orders order = ordersRepository.findById(id).orElseThrow(() -> new BusinessException("订单不存在"));
    return convertVO(order);
  }

  // 根据订单标识查询订单
  public OrderVO getOrderByCode(String orderCode) {

    Orders order = ordersRepository.findByOrderCode(orderCode);

    if (order == null) {

      throw new BusinessException("订单不存在");
    }

    return convertVO(order);
  }

  // 查询最近订单
  public List<OrderVO> getRecentOrders() {

    return ordersRepository.findTop5ByOrderByCreateTimeDesc().stream()
        .map(this::convertVO)
        .toList();
  }

  // 查询当前登录用户自己的订单
  public List<OrderVO> getMyOrders(Long userId) {

    if (userId == null) {
      throw new BusinessException("登录信息无效");
    }

    if (!userRepository.existsById(userId)) {
      throw new BusinessException("用户不存在");
    }

    return ordersRepository.findByUser_IdOrderByCreateTimeDesc(userId).stream()
        .map(this::convertVO)
        .toList();
  }

  // 查询当前用户自己的订单
  private Orders getOwnedOrder(Long orderId, Long userId) {

    if (userId == null) {

      throw new BusinessException("登录信息无效");
    }

    if (orderId == null || orderId <= 0) {
      throw new BusinessException("订单ID无效");
    }
    return ordersRepository
        .findByIdAndUser_Id(orderId, userId)
        .orElseThrow(() -> new BusinessException("订单不存在或不属于当前用户"));
  }

  /** 演示支付只允许在开发环境使用，真实收款需要另行接入验签后的支付通知。 */
  @Transactional
  public OrderVO payOrder(Long id, Long userId) {
    if (!developmentFeatures.isMockPaymentEnabled()) {
      throw new BusinessException("在线支付尚未接入，不能将订单标记为已支付");
    }
    return transition(
        getOwnedOrder(id, userId), OrderStatus.WAIT_PAY, OrderStatus.PAID, "只有待支付订单可以支付");
  }

  /** 锁定订单后再接单，防止与顾客取消同时成功。 */
  @Transactional
  public OrderVO acceptOrder(Long id) {
    return transition(
        getOrderForUpdate(id), OrderStatus.PAID, OrderStatus.MAKING, "只有已支付且未接单的订单可以接单");
  }

  /** 完成订单不能跳过制作状态。 */
  @Transactional
  public OrderVO finishOrder(Long id) {
    return transition(
        getOrderForUpdate(id), OrderStatus.MAKING, OrderStatus.FINISHED, "只有制作中的订单可以完成");
  }

  /** 已开始制作的订单禁止顾客直接取消；真实已付款订单需经过退款流程。 */
  @Transactional
  public OrderVO cancelOrder(Long id, Long userId) {
    Orders order = getOwnedOrder(id, userId);
    Integer status = order.getStatus();
    boolean unpaid = Integer.valueOf(OrderStatus.WAIT_PAY).equals(status);
    boolean mockPaid =
        Integer.valueOf(OrderStatus.PAID).equals(status)
            && developmentFeatures.isMockPaymentEnabled();
    if (!unpaid && !mockPaid) {
      throw new BusinessException("当前订单不能直接取消，请联系商家处理");
    }
    order.setStatus(OrderStatus.CANCEL);
    return convertVO(ordersRepository.save(order));
  }

  /** 所有单步状态流转复用相同校验，调用方必须已在事务内锁定订单。 */
  private OrderVO transition(Orders order, int expected, int target, String message) {
    if (!Integer.valueOf(expected).equals(order.getStatus())) {
      throw new BusinessException(message);
    }
    order.setStatus(target);
    return convertVO(ordersRepository.save(order));
  }

  // Entity转换VO
  private OrderVO convertVO(Orders order) {

    OrderVO vo = new OrderVO();

    // 设置id
    vo.setId(order.getId());

    // 设置总价
    vo.setTotalPrice(order.getTotalPrice());

    // 设置订单类型
    vo.setOrderType(order.getOrderType());

    // 设置订单类型名称
    vo.setOrderTypeName(OrderType.getName(order.getOrderType()));

    /*
     * 取得餐桌编号快照。
     *
     * 历史桌号订单可能没有table_code，
     * 因此兼容读取旧order_code。
     */
    String tableCode = order.getTableCode();

    if (!hasText(tableCode) && Integer.valueOf(OrderType.TABLE).equals(order.getOrderType())) {

      tableCode = order.getOrderCode();
    }

    /*
     * orderCode继续兼容原有小程序页面：
     *
     * 堂食订单返回桌号；
     * 取餐订单返回取餐号。
     */
    if (Integer.valueOf(OrderType.TABLE).equals(order.getOrderType())) {

      vo.setOrderCode(tableCode);

    } else {

      vo.setOrderCode(order.getOrderCode());
    }

    vo.setTableCode(tableCode);

    RestaurantTable restaurantTable = order.getRestaurantTable();

    if (restaurantTable != null) {

      vo.setTableId(restaurantTable.getId());

      vo.setTableName(restaurantTable.getTableName());
    }

    // 设置订单状态
    vo.setStatus(order.getStatus());

    // 设置订单状态名称
    vo.setStatusName(OrderStatus.getName(order.getStatus()));

    // 设置创建订单时间
    vo.setCreateTime(order.getCreateTime());

    // 设置订单备注
    vo.setRemark(order.getRemark());

    List<OrderItemDTO> items =
        order.getItems().stream()
            .map(
                item -> {
                  OrderItemDTO dto = new OrderItemDTO();

                  dto.setDishId(item.getDish().getId());

                  dto.setDishName(item.getDishName());

                  dto.setPrice(item.getPrice());

                  dto.setQuantity(item.getQuantity());

                  List<OrderItemOptionDTO> optionDTOs =
                      item.getPackageSelections() == null
                          ? List.of()
                          : item.getPackageSelections().stream()
                              .sorted(
                                  (left, right) ->
                                      Integer.compare(left.getSortOrder(), right.getSortOrder()))
                              .map(
                                  option -> {
                                    OrderItemOptionDTO optionDTO = new OrderItemOptionDTO();
                                    optionDTO.setGroupId(option.getPackageGroupId());
                                    optionDTO.setSelectedDishId(option.getSelectedDishId());
                                    optionDTO.setGroupName(option.getGroupName());
                                    optionDTO.setSelectedDishName(option.getSelectedDishName());
                                    optionDTO.setAdditionalPrice(
                                        option.getAdditionalPrice().doubleValue());
                                    optionDTO.setQuantity(option.getQuantity());
                                    optionDTO.setSortOrder(option.getSortOrder());
                                    return optionDTO;
                                  })
                              .toList();
                  dto.setDishType(optionDTOs.isEmpty() ? "NORMAL" : "PACKAGE");
                  dto.setPackageSelections(optionDTOs);

                  return dto;
                })
            .toList();

    vo.setItems(items);

    return vo;
  }

  /** 校验订单类型和基础参数。 */
  private void validateOrderType(OrderDTO dto) {

    if (dto == null) {

      throw new BusinessException("订单参数不能为空");
    }

    Integer type = dto.getOrderType();

    if (type == null) {

      throw new BusinessException("订单类型不能为空");
    }

    if (type != OrderType.TABLE && type != OrderType.PICKUP) {

      throw new BusinessException("订单类型错误");
    }

    /*
     * 桌号订单必须提供tableCode。
     *
     * 为了兼容旧版小程序，
     * 暂时也允许从orderCode读取，
     * 但之后仍会去数据库验证。
     */
    if (type == OrderType.TABLE && !hasText(dto.getTableCode()) && !hasText(dto.getOrderCode())) {

      throw new BusinessException("餐桌编号不能为空");
    }

    /*
     * 取餐订单不能由前端传桌号或取餐号。
     */
    if (type == OrderType.PICKUP && (hasText(dto.getTableCode()) || hasText(dto.getOrderCode()))) {

      throw new BusinessException("取餐订单编号由系统生成");
    }
  }

  /**
   * 查找堂食订单使用的真实餐桌。
   *
   * <p>新版前端使用tableCode。 旧版前端暂时兼容orderCode。
   */
  private RestaurantTable resolveAvailableTable(OrderDTO dto) {

    String requestedCode = dto.getTableCode();

    /*
     * 兼容还没有升级的小程序。
     */
    if (!hasText(requestedCode)) {

      requestedCode = dto.getOrderCode();
    }

    if (!hasText(requestedCode)) {

      throw new BusinessException("餐桌编号不能为空");
    }

    String normalizedCode = requestedCode.trim().toUpperCase(Locale.ROOT);

    RestaurantTable restaurantTable =
        restaurantTableRepository.findByTableCodeAndStatus(normalizedCode, 1);

    if (restaurantTable == null) {

      throw new BusinessException("餐桌不存在或已停用");
    }

    return restaurantTable;
  }

  /** 判断字符串是否有实际内容。 */
  private boolean hasText(String text) {

    return text != null && !text.isBlank();
  }

  private Orders getOrderForUpdate(Long id) {
    if (id == null || id <= 0) {
      throw new BusinessException("订单ID无效");
    }
    return ordersRepository.findByIdForUpdate(id).orElseThrow(() -> new BusinessException("订单不存在"));
  }

  /**
   * 校验当前餐厅是否允许这种订单类型。
   *
   * <p>前端页面限制只是用户体验， 真正的安全限制必须由后端执行。
   */
  private void validateRestaurantMode(OrderDTO dto) {

    Integer orderMode = restaurantConfigService.getOrderMode();

    Integer orderType = dto.getOrderType();

    /*
     * 模式0：
     * 仅支持桌号订单。
     */
    if (orderMode == 0) {

      if (orderType != OrderType.TABLE) {

        throw new BusinessException("当前餐厅仅支持桌号点餐");
      }

      return;
    }

    /*
     * 模式1：
     * 仅支持取餐订单。
     */
    if (orderMode == 1) {

      if (orderType != OrderType.PICKUP) {

        throw new BusinessException("当前餐厅仅支持到店取餐");
      }

      return;
    }

    /*
     * 模式2：
     * 两种订单均允许。
     */
    if (orderMode == 2) {

      return;
    }

    /*
     * 理论上RestaurantConfigService
     * 已经阻止非法配置。
     *
     * 这里再防御一次。
     */
    throw new BusinessException("餐厅订单模式配置无效");
  }
}
