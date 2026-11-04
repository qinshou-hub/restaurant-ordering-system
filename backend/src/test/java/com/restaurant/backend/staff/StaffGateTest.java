package com.restaurant.backend.staff;

import static com.restaurant.backend.staff.StaffPermissions.*;
import static org.junit.jupiter.api.Assertions.*;

import com.restaurant.backend.entity.User;
import org.junit.jupiter.api.Test;

class StaffGateTest {
  User user(Role r) {
    User u = new User();
    u.setRole(1);
    u.setStaffRole(r);
    return u;
  }

  @Test
  void waiterCanOrderButCannotReceiveOrExport() {
    User u = user(Role.WAITER);
    assertTrue(StaffGate.allowed(u, "POST", "/api/dining/manage/bills/1/batches"));
    assertTrue(StaffGate.allowed(u, "GET", "/api/dishes"));
    assertFalse(StaffGate.allowed(u, "PUT", "/api/dining/manage/bills/1/receive"));
    assertFalse(StaffGate.allowed(u, "GET", "/api/dining/manage/reports/export"));
    assertFalse(StaffGate.allowed(u, "GET", "/api/orders/manage/report/export"));
  }

  @Test
  void kitchenOnlyGetsItsSanitizedProductionEndpoint() {
    User u = user(Role.KITCHEN);
    assertTrue(StaffGate.allowed(u, "GET", "/api/dining/manage/kitchen"));
    assertTrue(StaffGate.allowed(u, "PUT", "/api/dining/manage/kitchen/bills/1/batches/2/ready"));
    for (String p :
        java.util.List.of(
            "/api/dining/manage/board",
            "/api/dining/manage/bills/1",
            "/api/dining/manage/kitchen/finance",
            "/api/dining/manage/new-private-view")) assertFalse(StaffGate.allowed(u, "GET", p));
  }

  @Test
  void cashierHasReportsButNotMenuMaintenance() {
    User u = user(Role.CASHIER);
    assertTrue(StaffGate.allowed(u, "GET", "/api/dining/manage/analytics"));
    assertTrue(StaffGate.allowed(u, "PUT", "/api/dining/manage/bills/1/receive"));
    assertFalse(StaffGate.allowed(u, "POST", "/api/dishes"));
    assertFalse(StaffGate.allowed(u, "POST", "/api/dining/manage/bills/1/batches"));
  }

  @Test
  void unassignedAndDisabledFailClosed() {
    assertFalse(StaffGate.allowed(user(Role.WAITER), "GET", "/api/staff"));
    User cashier = user(Role.CASHIER);
    assertFalse(StaffGate.allowed(cashier, "GET", "/api/staff"));
    cashier.setStaffManageDelegated(true);
    assertTrue(StaffGate.allowed(cashier, "GET", "/api/staff"));
    assertFalse(StaffGate.allowed(user(null), "GET", "/api/categories"));
    User u = user(Role.OWNER);
    u.setStaffEnabled(false);
    assertFalse(StaffGate.allowed(u, "POST", "/api/dishes"));
  }
}
