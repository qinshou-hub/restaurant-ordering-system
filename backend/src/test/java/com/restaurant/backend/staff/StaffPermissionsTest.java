package com.restaurant.backend.staff;

import static com.restaurant.backend.staff.StaffPermissions.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class StaffPermissionsTest {
  @Test
  void unassignedHasNoPermissions() {
    assertTrue(actions(null).isEmpty());
  }

  @Test
  void ownerAndManagerHaveAllBusinessPermissions() {
    assertEquals(Action.values().length, actions(Role.OWNER).size());
    assertEquals(actions(Role.OWNER), actions(Role.MANAGER));
  }

  @Test
  void waiterCannotReceiveOrExport() {
    assertTrue(actions(Role.WAITER).contains(Action.ORDER_FOR_GUEST));
    assertFalse(actions(Role.WAITER).contains(Action.RECEIVE));
    assertFalse(actions(Role.WAITER).contains(Action.EXPORT));
    assertFalse(actions(Role.WAITER).contains(Action.RETURN));
  }

  @Test
  void kitchenOnlyHasProductionViewAndReady() {
    assertEquals(java.util.Set.of(Action.KITCHEN_VIEW, Action.READY), actions(Role.KITCHEN));
  }

  @Test
  void cashierReceivesButCannotMaintainMenu() {
    assertTrue(actions(Role.CASHIER).contains(Action.RECEIVE));
    assertFalse(actions(Role.CASHIER).contains(Action.MENU_MANAGE));
  }

  @Test
  void managerCannotPromoteDemoteOrDismissManager() {
    assertFalse(canManage(Role.MANAGER, false, Role.MANAGER, Role.WAITER));
    assertFalse(canManage(Role.MANAGER, false, Role.WAITER, Role.MANAGER));
    assertFalse(canManage(Role.MANAGER, false, Role.MANAGER, null));
    assertTrue(canManage(Role.MANAGER, false, null, Role.CASHIER));
  }

  @Test
  void ownerCannotAppointOrRemoveOwner() {
    assertFalse(canManage(Role.OWNER, false, Role.OWNER, null));
    assertFalse(canManage(Role.OWNER, false, Role.MANAGER, Role.OWNER));
    assertTrue(canManage(Role.OWNER, false, Role.MANAGER, null));
  }

  @Test
  void cashierDelegationDoesNotAllowPeerOrSuperiorChanges() {
    assertFalse(canManage(Role.CASHIER, false, null, Role.WAITER));
    assertTrue(canManage(Role.CASHIER, true, null, Role.WAITER));
    assertTrue(canManage(Role.CASHIER, true, Role.KITCHEN, null));
    assertFalse(canManage(Role.CASHIER, true, Role.MANAGER, Role.WAITER));
    assertFalse(canManage(Role.CASHIER, true, Role.CASHIER, null));
    assertFalse(canManage(Role.CASHIER, true, Role.WAITER, Role.CASHIER));
  }

  @Test
  void defaultsCannotBeMutated() {
    assertThrows(UnsupportedOperationException.class, () -> actions(Role.OWNER).clear());
    assertThrows(UnsupportedOperationException.class, () -> actions(Role.WAITER).clear());
  }
}
