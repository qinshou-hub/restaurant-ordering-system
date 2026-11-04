package com.restaurant.backend.staff;

import static com.restaurant.backend.staff.StaffPermissions.*;

import com.restaurant.backend.entity.User;

/** HTTP 最小权限表：未知经营路由只允许店长/经理，后厨不返回财务 DTO。 */
public final class StaffGate {
  private StaffGate() {}

  public static boolean allowed(User user, String method, String path) {
    if (Boolean.FALSE.equals(user.getStaffEnabled())) return false;
    if (path.startsWith("/api/staff"))
      return user.getStaffRole() == Role.OWNER
          || user.getStaffRole() == Role.MANAGER
          || user.getStaffRole() == Role.CASHIER
              && Boolean.TRUE.equals(user.getStaffManageDelegated());
    if (user.getStaffRole() == null) return false;
    boolean get = "GET".equals(method);
    if (get
        && (path.equals("/api/config")
            || path.equals("/api/categories/menu")
            || path.equals("/api/dishes")
            || path.matches("/api/dishes/(category/.*|[^/]+/(detail|package-selection))")
            || path.startsWith("/api/tables/code/"))) return true;
    Action required = null;
    if (path.equals("/api/dining/manage/layout"))
      return get && actions(user.getStaffRole()).contains(Action.BILL_VIEW);
    if (path.startsWith("/api/dining/manage/layout/"))
      return actions(user.getStaffRole()).contains(Action.TABLE_MANAGE)
          && ((get && path.equals("/api/dining/manage/layout/draft"))
              || ("PUT".equals(method)
                  && (path.equals("/api/dining/manage/layout/draft")
                      || path.equals("/api/dining/manage/layout/publish"))));
    if (get && path.equals("/api/dining/manage/kitchen")) required = Action.KITCHEN_VIEW;
    else if ("PUT".equals(method)
        && path.matches(
            "/api/dining/manage/kitchen/bills/[0-9]+/batches/[0-9]+/(ready|returns-ack)"))
      required = Action.READY;
    else if (path.startsWith("/api/dining/manage")) {
      if (get) {
        if (path.equals("/api/dining/manage/analytics")) required = Action.ANALYTICS;
        else if (path.matches("/api/dining/manage/bills/[0-9]+/batches/[0-9]+/review-sheet"))
          required = Action.REVIEW;
        else if (path.matches("/api/dining/manage/reports(/export)?")) required = Action.EXPORT;
        else if (path.matches("/api/dining/manage/(board|bills/[0-9]+)"))
          required = Action.BILL_VIEW;
      } else if (path.endsWith("/open")) required = Action.TABLE_OPEN;
      else if (path.endsWith("/batches")) required = Action.ORDER_FOR_GUEST;
      else if (path.endsWith("/accept") || path.endsWith("/reject")) required = Action.REVIEW;
      else if (path.endsWith("/serve")) required = Action.SERVE;
      else if (path.endsWith("/return")) required = Action.RETURN;
      else if (path.endsWith("/checkout")) required = Action.CHECKOUT_REQUEST;
      else if (path.endsWith("/receive")) required = Action.RECEIVE;
      else if (path.endsWith("/close")) required = Action.CLOSE;
      else if (path.endsWith("/reopen")) required = Action.REOPEN;
      else if (path.endsWith("/cancel")) required = Action.RECOVER;
    }
    if (required != null) return actions(user.getStaffRole()).contains(required);
    // 旧取餐、菜品维护、图片识别等路径不向堂食受限岗位放开。
    return user.getStaffRole() == Role.OWNER || user.getStaffRole() == Role.MANAGER;
  }
}
