package com.restaurant.backend.util;

import com.restaurant.backend.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JwtUtil {

  private final SecretKey secretKey;

  private final long expiration;

  public JwtUtil(
      @Value("${jwt.secret}") String secret, @Value("${jwt.expiration}") long expiration) {

    byte[] keyBytes = Decoders.BASE64.decode(secret);

    this.secretKey = Keys.hmacShaKeyFor(keyBytes);
    if (expiration <= 0) {
      throw new IllegalArgumentException("JWT有效期必须大于0");
    }
    this.expiration = expiration;
  }

  /** 根据用户信息生成 Token */
  public String generateToken(User user) {

    Instant now = Instant.now();

    return Jwts.builder()

        // subject保存用户ID
        .subject(String.valueOf(user.getId()))

        // 保存用户角色
        .claim("role", user.getRole())

        // Token签发时间
        .issuedAt(Date.from(now))

        // Token过期时间
        .expiration(Date.from(now.plusMillis(expiration)))

        // 使用服务器密钥签名
        .signWith(secretKey)
        .compact();
  }

  /** 解析 Token 中的全部 Claims */
  private Claims parseClaims(String token) {

    return Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload();
  }

  /** 从 Token 中取得用户ID */
  public Long getUserId(String token) {

    String subject = parseClaims(token).getSubject();

    return Long.valueOf(subject);
  }

  /** 一次验签同时验证到期时间和用户ID，畸形 Token 按未登录处理。 */
  public Optional<Long> resolveUserId(String token) {
    try {
      Claims claims = parseClaims(token);
      if (claims.getExpiration() == null || claims.getSubject() == null) {
        return Optional.empty();
      }
      long id = Long.parseLong(claims.getSubject());
      return id > 0 ? Optional.of(id) : Optional.empty();
    } catch (JwtException | IllegalArgumentException error) {
      return Optional.empty();
    }
  }

  /** 从 Token 中取得用户角色 */
  public Integer getRole(String token) {

    Object role = parseClaims(token).get("role");

    if (role instanceof Number number) {

      return number.intValue();
    }

    return null;
  }

  /** 判断 Token 是否有效 */
  public boolean isValid(String token) {
    return resolveUserId(token).isPresent();
  }
}
