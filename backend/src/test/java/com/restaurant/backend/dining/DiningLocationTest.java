package com.restaurant.backend.dining;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;

class DiningLocationTest {
  final RestaurantRepository restaurants = mock(RestaurantRepository.class);
  final Restaurant r = new Restaurant();
  final MutableClock clock = new MutableClock();
  final DiningLocationService service =
      new DiningLocationService(
          restaurants, mock(UserRepository.class), mock(AuditLogRepository.class), clock);

  static class MutableClock extends Clock {
    Instant now = Instant.parse("2026-10-25T00:00:00Z");

    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    public Clock withZone(ZoneId z) {
      return this;
    }

    public Instant instant() {
      return now;
    }
  }

  @BeforeEach
  void setup() {
    RestaurantContext.set(1L);
    r.setId(1L);
    r.setLatitude(31.2304);
    r.setLongitude(121.4737);
    r.setLocationRadius(150);
    when(restaurants.findById(1L)).thenReturn(Optional.of(r));
  }

  @AfterEach
  void clear() {
    RestaurantContext.set(null);
  }

  DiningLocationService.Proof proof(String token, Double lat, Double lon, Double accuracy) {
    return new DiningLocationService.Proof(token, lat, lon, accuracy);
  }

  @Test
  void acceptsNearbyAndReturnsFourHoursWithoutRetainingCoordinates() {
    var c = service.challenge(2L, 3L);
    var until = service.verify(proof(c.ticket(), 31.2304, 121.4737, 80d), 2L, 3L);
    assertEquals(clock.now.plusSeconds(14400), until);
    assertTrue(service.valid(until));
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), 31.2304, 121.4737, 10d), 2L, 3L));
  }

  @Test
  void rejectsFarAwayEvenWhenAccuracyIsGood() {
    var c = service.challenge(2L, 3L);
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), 31.25, 121.4737, 10d), 2L, 3L));
  }

  @Test
  void rejectsPoorOrInvalidAccuracy() {
    for (Double a : Arrays.asList(null, 0d, -1d, 80.01, Double.NaN, Double.POSITIVE_INFINITY)) {
      var c = service.challenge(2L, 3L);
      assertThrows(
          BusinessException.class,
          () -> service.verify(proof(c.ticket(), 31.2304, 121.4737, a), 2L, 3L));
    }
  }

  @Test
  void rejectsCoordinatesOutsideBoundsOrNonfinite() {
    for (Double lat : Arrays.asList(null, 91d, Double.NaN, Double.POSITIVE_INFINITY)) {
      var c = service.challenge(2L, 3L);
      assertThrows(
          BusinessException.class,
          () -> service.verify(proof(c.ticket(), lat, 121.4737, 10d), 2L, 3L));
    }
  }

  @Test
  void tokenBoundToUserRestaurantAndMeal() {
    var c = service.challenge(2L, 3L);
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), 31.2304, 121.4737, 10d), 4L, 3L));
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), 31.2304, 121.4737, 10d), 2L, 9L));
    RestaurantContext.set(9L);
    var other = new Restaurant();
    other.setId(9L);
    other.setLatitude(r.getLatitude());
    other.setLongitude(r.getLongitude());
    other.setLocationRadius(150);
    when(restaurants.findById(9L)).thenReturn(Optional.of(other));
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), 31.2304, 121.4737, 10d), 2L, 3L));
  }

  @Test
  void tokensExpireAndOlderTokenIsReplaced() {
    var a = service.challenge(2L, 3L);
    var b = service.challenge(2L, 3L);
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(a.ticket(), 31.2304, 121.4737, 10d), 2L, 3L));
    clock.now = clock.now.plusSeconds(60);
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(b.ticket(), 31.2304, 121.4737, 10d), 2L, 3L));
  }

  @Test
  void missingConfigurationNeverDisablesValidation() {
    r.setLatitude(null);
    assertThrows(BusinessException.class, () -> service.challenge(2L, 3L));
  }

  @Test
  void radiusNotExpandedByReportedAccuracy() {
    var c = service.challenge(2L, 3L);
    double lat = r.getLatitude() + 180d / Math.PI * (155d / 6371008.8);
    assertThrows(
        BusinessException.class,
        () -> service.verify(proof(c.ticket(), lat, r.getLongitude(), 80d), 2L, 3L));
  }

  @Test
  void distanceAndGrantExpiryBoundaries() {
    assertEquals(0, DiningLocationService.distance(30, 120, 30, 120));
    assertFalse(service.valid(clock.now));
    assertFalse(service.valid(null));
    assertFalse(DiningLocationService.coordinates(30d, 181d));
  }
}
