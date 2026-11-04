package com.restaurant.backend.layout;

import static com.restaurant.backend.layout.DiningLayoutService.*;
import static org.junit.jupiter.api.Assertions.*;

import com.restaurant.backend.exception.BusinessException;
import java.util.*;
import org.junit.jupiter.api.Test;

class DiningLayoutValidationTest {
  Element table(long id) {
    return new Element("table" + id, "TABLE", id, "", 40, 40, 100, 80, 0, "RECT");
  }

  Plan plan(Element... elements) {
    return new Plan(List.of(new Floor("f1", "一楼", List.of(elements))));
  }

  @Test
  void validPlanAndEmptyPlan() {
    assertDoesNotThrow(() -> validate(plan(table(1)), Set.of(1L)));
    assertDoesNotThrow(() -> validate(new Plan(List.of()), Set.of()));
  }

  @Test
  void foreignAndDuplicateTablesAreRejected() {
    assertThrows(BusinessException.class, () -> validate(plan(table(2)), Set.of(1L)));
    var t = new Element("other", "TABLE", 1L, "", 200, 40, 100, 80, 0, "ROUND");
    assertThrows(BusinessException.class, () -> validate(plan(table(1), t), Set.of(1L)));
  }

  @Test
  void crossFloorDuplicatesAreRejected() {
    var p =
        new Plan(
            List.of(
                new Floor("f1", "一楼", List.of(table(1))),
                new Floor(
                    "f2",
                    "二楼",
                    List.of(new Element("t2", "TABLE", 1L, "", 0, 0, 100, 80, 0, "RECT")))));
    assertThrows(BusinessException.class, () -> validate(p, Set.of(1L)));
  }

  @Test
  void outOfBoundsAndNonfiniteRejected() {
    for (double x : new double[] {Double.NaN, Double.POSITIVE_INFINITY, -1, 950}) {
      var e = new Element("t", "TABLE", 1L, "", x, 0, 100, 80, 0, "RECT");
      assertThrows(BusinessException.class, () -> validate(plan(e), Set.of(1L)));
    }
  }

  @Test
  void duplicateFloorNamesAndUnknownKindsRejected() {
    assertThrows(
        BusinessException.class,
        () ->
            validate(
                new Plan(
                    List.of(new Floor("f1", "一楼", List.of()), new Floor("f2", "一楼", List.of()))),
                Set.of()));
    assertThrows(
        BusinessException.class,
        () ->
            validate(
                plan(new Element("x", "UNKNOWN", null, "", 0, 0, 100, 80, 0, "RECT")), Set.of()));
  }

  @Test
  void architectureMustNotBindTable() {
    assertThrows(
        BusinessException.class,
        () ->
            validate(plan(new Element("x", "WALL", 1L, "", 0, 0, 100, 10, 0, "RECT")), Set.of(1L)));
  }
}
