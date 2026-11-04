package com.restaurant.backend.audit;

import com.restaurant.backend.dto.AdminPage;
import com.restaurant.backend.entity.AuditLog;
import com.restaurant.backend.entity.User;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.AuditLogRepository;
import com.restaurant.backend.repository.UserRepository;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AdminQueryService {
  public record UserRow(
      Long id, String nickname, Integer role, String roleName, Long restaurantId) {
    public UserRow(Long id, String nickname, Integer role, String roleName) {
      this(id, nickname, role, roleName, null);
    }

    public static UserRow of(User user) {
      return new UserRow(
          user.getId(),
          user.getNickname(),
          user.getRole(),
          com.restaurant.backend.common.UserRole.getName(user.getRole()),
          user.getRestaurantId());
    }
  }

  public record LogRow(
      Long id,
      Long actorId,
      String actorName,
      Integer actorRole,
      String action,
      String objectType,
      Long objectId,
      String objectName,
      String summary,
      LocalDateTime occurredAt,
      Long restaurantId) {
    static LogRow of(AuditLog log) {
      return new LogRow(
          log.getId(),
          log.getActorId(),
          log.getActorName(),
          log.getActorRole(),
          log.getAction(),
          log.getObjectType(),
          log.getObjectId(),
          log.getObjectName(),
          log.getSummary(),
          log.getOccurredAt(),
          log.getRestaurantId());
    }
  }

  private final AuditLogRepository logs;
  private final UserRepository users;

  public AdminQueryService(AuditLogRepository logs, UserRepository users) {
    this.logs = logs;
    this.users = users;
  }

  public AdminPage<UserRow> users(Long userId, int page, int size) {
    validateId(userId);
    var paging = paging(page, size, Sort.by("id"));
    Specification<User> specification =
        (root, query, cb) -> userId == null ? cb.conjunction() : cb.equal(root.get("id"), userId);
    return AdminPage.of(users.findAll(specification, paging).map(UserRow::of));
  }

  /** 日期含首尾整天；使用右开区间，避免遗漏毫秒/微秒记录。 */
  public AdminPage<LogRow> logs(
      Long actorId, String action, LocalDate from, LocalDate to, int page, int size) {
    validateId(actorId);
    if (action != null && !action.isBlank() && !ManagementAudit.actions().contains(action))
      throw new BusinessException("操作类型无效");
    if (from != null && to != null && from.isAfter(to)) throw new BusinessException("开始日期不能晚于结束日期");
    if (to != null && to.getYear() >= 9999) throw new BusinessException("结束日期超出范围");
    Specification<AuditLog> specification =
        (root, query, cb) -> {
          var conditions = new java.util.ArrayList<jakarta.persistence.criteria.Predicate>();
          if (actorId != null) conditions.add(cb.equal(root.get("actorId"), actorId));
          if (action != null && !action.isBlank())
            conditions.add(cb.equal(root.get("action"), action));
          if (from != null)
            conditions.add(cb.greaterThanOrEqualTo(root.get("occurredAt"), from.atStartOfDay()));
          if (to != null)
            conditions.add(cb.lessThan(root.get("occurredAt"), to.plusDays(1).atStartOfDay()));
          return cb.and(conditions.toArray(jakarta.persistence.criteria.Predicate[]::new));
        };
    return AdminPage.of(
        logs.findAll(
                specification, paging(page, size, Sort.by(Sort.Direction.DESC, "occurredAt", "id")))
            .map(LogRow::of));
  }

  private static void validateId(Long id) {
    if (id != null && id <= 0) throw new BusinessException("用户ID必须为正整数");
  }

  private static PageRequest paging(int page, int size, Sort sort) {
    if (page < 0 || page > 10000 || size < 1 || size > 50)
      throw new BusinessException("分页参数无效，每页最多50条");
    return PageRequest.of(page, size, sort);
  }
}
