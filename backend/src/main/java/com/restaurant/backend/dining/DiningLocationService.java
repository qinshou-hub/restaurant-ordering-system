package com.restaurant.backend.dining;

import com.restaurant.backend.entity.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.*;
import com.restaurant.backend.restaurant.RestaurantContext;
import jakarta.persistence.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 到店辅助校验，不将客户端坐标视为不可伪造证明；不记录顾客坐标。 */
@Service
public class DiningLocationService {
  public static final int DEFAULT_RADIUS = 150,
      MAX_ACCURACY = 80,
      TICKET_SECONDS = 60,
      GRANT_HOURS = 4;
  private final RestaurantRepository restaurants;
  private final UserRepository users;
  private final AuditLogRepository logs;
  @PersistenceContext private EntityManager em;
  private final Clock clock;
  private final Map<String, Ticket> tickets = new HashMap<>();
  private final SecureRandom random = new SecureRandom();

  record Ticket(Long user, Long restaurant, Long bill, Instant expires) {}

  public record Proof(String ticket, Double latitude, Double longitude, Double accuracy) {}

  public record Configuration(
      Double latitude, Double longitude, Integer radius, String coordinateType) {}

  public record Challenge(String ticket, int expiresInSeconds, int maxAccuracy, int radius) {}

  @org.springframework.beans.factory.annotation.Autowired
  public DiningLocationService(
      RestaurantRepository restaurants, UserRepository users, AuditLogRepository logs) {
    this(restaurants, users, logs, Clock.systemUTC());
  }

  DiningLocationService(
      RestaurantRepository restaurants,
      UserRepository users,
      AuditLogRepository logs,
      Clock clock) {
    this.restaurants = restaurants;
    this.users = users;
    this.logs = logs;
    this.clock = clock;
  }

  private static BusinessException error(String text) {
    return new BusinessException(text);
  }

  private void admin(Long actor) {
    var u = users.findById(actor).orElseThrow(() -> error("账号不存在"));
    if (!Integer.valueOf(2).equals(u.getRole())) throw error("仅管理员可设置餐厅定位");
  }

  @Transactional(readOnly = true)
  public Configuration configuration(Long id, Long actor) {
    admin(actor);
    var r = restaurants.findById(id).orElseThrow(() -> error("餐厅不存在"));
    return new Configuration(
        r.getLatitude(),
        r.getLongitude(),
        r.getLocationRadius() == null ? DEFAULT_RADIUS : r.getLocationRadius(),
        "gcj02");
  }

  @Transactional
  public Configuration configure(Long id, Configuration dto, Long actor) {
    admin(actor);
    if (dto == null
        || !"gcj02".equals(dto.coordinateType())
        || !coordinates(dto.latitude(), dto.longitude())
        || dto.latitude() == 0 && dto.longitude() == 0
        || dto.radius() == null
        || dto.radius() < 50
        || dto.radius() > 300) throw error("请设置有效GCJ-02坐标及50至300米范围");
    var r = em.find(Restaurant.class, id, LockModeType.PESSIMISTIC_WRITE);
    if (r == null) throw error("餐厅不存在");
    r.setLatitude(dto.latitude());
    r.setLongitude(dto.longitude());
    r.setLocationRadius(dto.radius());
    var u = users.findById(actor).orElseThrow();
    var log =
        new AuditLog(
            actor,
            u.getNickname() == null ? "管理员" : u.getNickname(),
            u.getRole(),
            "餐厅定位配置",
            "餐厅",
            id,
            r.getName(),
            "更新门店位置及入桌范围：" + dto.radius() + "米；GCJ-02",
            LocalDateTime.now(ZoneId.of("Asia/Shanghai")));
    log.setRestaurantId(id);
    logs.save(log);
    return new Configuration(r.getLatitude(), r.getLongitude(), r.getLocationRadius(), "gcj02");
  }

  private Restaurant current() {
    var r = restaurants.findById(RestaurantContext.requireId()).orElseThrow(() -> error("餐厅不存在"));
    if (!Integer.valueOf(1).equals(r.getStatus())) throw error("餐厅已停用");
    if (!coordinates(r.getLatitude(), r.getLongitude())
        || r.getLatitude() == 0 && r.getLongitude() == 0
        || r.getLocationRadius() == null
        || r.getLocationRadius() < 50
        || r.getLocationRadius() > 300) throw error("餐厅尚未配置有效位置，请联系店员代点并由管理员设置");
    return r;
  }

  public synchronized Challenge challenge(Long user, Long bill) {
    var r = current();
    Instant now = clock.instant();
    tickets.entrySet().removeIf(e -> !e.getValue().expires().isAfter(now));
    if (tickets.size() >= 5000) throw error("定位请求繁忙，请稍后重试或联系店员代点");
    // 同一顾客同店只保留最新一次定位请求，限制内存并拒绝旧页面结果。
    tickets
        .entrySet()
        .removeIf(
            e -> e.getValue().user().equals(user) && e.getValue().restaurant().equals(r.getId()));
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String token = HexFormat.of().formatHex(bytes);
    tickets.put(token, new Ticket(user, r.getId(), bill, now.plusSeconds(TICKET_SECONDS)));
    return new Challenge(token, TICKET_SECONDS, MAX_ACCURACY, r.getLocationRadius());
  }

  public synchronized Instant verify(Proof proof, Long user, Long bill) {
    var r = current();
    if (proof == null || proof.ticket() == null || proof.ticket().length() != 64)
      throw error("请重新获取定位后加入本桌");
    Ticket t = tickets.get(proof.ticket());
    if (t == null
        || !t.user().equals(user)
        || !t.restaurant().equals(r.getId())
        || !t.bill().equals(bill)
        || !t.expires().isAfter(clock.instant())) throw error("定位验证请求已失效，请重新定位");
    // 有效请求仅使用一次；失败也必须重新采集，不能反复猜测坐标。
    tickets.remove(proof.ticket());
    if (!coordinates(proof.latitude(), proof.longitude())
        || proof.accuracy() == null
        || !Double.isFinite(proof.accuracy())
        || proof.accuracy() <= 0
        || proof.accuracy() > MAX_ACCURACY) throw error("定位精度不足，请开启精确位置后重试或联系店员代点");
    if (distance(r.getLatitude(), r.getLongitude(), proof.latitude(), proof.longitude())
        > r.getLocationRadius()) throw error("当前位置不在餐厅点餐范围内，请到店后重试或联系店员代点");
    return clock.instant().plus(Duration.ofHours(GRANT_HOURS));
  }

  public boolean valid(Instant until) {
    return until != null && until.isAfter(clock.instant());
  }

  static boolean coordinates(Double lat, Double lon) {
    return lat != null
        && lon != null
        && Double.isFinite(lat)
        && Double.isFinite(lon)
        && Math.abs(lat) <= 90
        && Math.abs(lon) <= 180;
  }

  public static double distance(double lat1, double lon1, double lat2, double lon2) {
    double a =
        Math.pow(Math.sin(Math.toRadians(lat2 - lat1) / 2), 2)
            + Math.cos(Math.toRadians(lat1))
                * Math.cos(Math.toRadians(lat2))
                * Math.pow(Math.sin(Math.toRadians(lon2 - lon1) / 2), 2);
    return 6371008.8 * 2 * Math.asin(Math.sqrt(Math.max(0, Math.min(1, a))));
  }
}
