package com.restaurant.backend.staff;

import java.util.*;

/** 岗位默认权限。餐厅归属、员工状态和账单状态须由调用端额外校验。 */
public final class StaffPermissions {
  private StaffPermissions() {}

  public static String name(Role role) {
    if (role == null) return "待分配岗位";
    return switch (role) {
      case OWNER -> "店长";
      case MANAGER -> "经理";
      case CASHIER -> "前台";
      case KITCHEN -> "后厨";
      case WAITER -> "服务员";
    };
  }

  public enum Role {
    OWNER,
    MANAGER,
    CASHIER,
    KITCHEN,
    WAITER
  }

  public enum Action {
    MENU_MANAGE,
    TABLE_MANAGE,
    ANALYTICS,
    EXPORT,
    BILL_VIEW,
    TABLE_OPEN,
    ORDER_FOR_GUEST,
    REVIEW,
    KITCHEN_VIEW,
    READY,
    SERVE,
    RETURN,
    CHECKOUT_REQUEST,
    RECEIVE,
    CLOSE,
    REOPEN,
    RECOVER
  }

  private static final Set<Action> CASHIER =
      Set.of(
          Action.ANALYTICS,
          Action.EXPORT,
          Action.BILL_VIEW,
          Action.TABLE_OPEN,
          Action.REVIEW,
          Action.RETURN,
          Action.CHECKOUT_REQUEST,
          Action.RECEIVE,
          Action.CLOSE,
          Action.REOPEN);
  private static final Set<Action> WAITER =
      Set.of(
          Action.BILL_VIEW,
          Action.TABLE_OPEN,
          Action.ORDER_FOR_GUEST,
          Action.REVIEW,
          Action.SERVE,
          Action.CHECKOUT_REQUEST);
  private static final Set<Action> KITCHEN = Set.of(Action.KITCHEN_VIEW, Action.READY);

  public static Set<Action> actions(Role role) {
    if (role == null) return Set.of();
    return switch (role) {
      case OWNER, MANAGER -> Collections.unmodifiableSet(EnumSet.allOf(Action.class));
      case CASHIER -> CASHIER;
      case WAITER -> WAITER;
      case KITCHEN -> KITCHEN;
    };
  }

  /** 只校验岗位升降边界；不能据此跨店、修改自身、授予老板身份或转移账号。 */
  public static boolean canManage(Role actor, boolean cashierDelegated, Role current, Role target) {
    if (actor == null || current == Role.OWNER || target == Role.OWNER) return false;
    Set<Role> allowed =
        switch (actor) {
          case OWNER -> Set.of(Role.MANAGER, Role.CASHIER, Role.KITCHEN, Role.WAITER);
          case MANAGER -> Set.of(Role.CASHIER, Role.KITCHEN, Role.WAITER);
          case CASHIER -> cashierDelegated ? Set.of(Role.KITCHEN, Role.WAITER) : Set.of();
          default -> Set.of();
        };
    // current=null 为待分配；target=null 为撤销岗位。不能通过撤职绕过上级保护。
    return !allowed.isEmpty()
        && (current == null || allowed.contains(current))
        && (target == null || allowed.contains(target));
  }
}
