package com.restaurant.backend.service;

import com.google.gson.*;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.RestaurantTableRepository;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** 凭据只留在服务端；缓存有界，不持久保存顾客信息。 */
@Service
public class TableCodeService {
  private final RestaurantTableRepository tables;
  private final RestClient client;
  private final String appId, secret, version;
  private final Gson gson = new Gson();
  private String token;
  private long tokenUntil;
  private final Map<String, String> images = new LinkedHashMap<>();

  @org.springframework.beans.factory.annotation.Autowired
  public TableCodeService(
      RestaurantTableRepository tables,
      @Value("${wechat.miniapp.app-id:}") String appId,
      @Value("${wechat.miniapp.app-secret:}") String secret,
      @Value("${wechat.miniapp.code-version:release}") String version) {
    this(tables, appId, secret, version, http());
  }

  TableCodeService(
      RestaurantTableRepository tables,
      String appId,
      String secret,
      String version,
      RestClient client) {
    this.tables = tables;
    this.appId = appId;
    this.secret = secret;
    this.version = version;
    this.client = client;
  }

  private static RestClient http() {
    var factory =
        new JdkClientHttpRequestFactory(
            HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
    factory.setReadTimeout(Duration.ofSeconds(15));
    return RestClient.builder()
        .baseUrl("https://api.weixin.qq.com")
        .requestFactory(factory)
        .build();
  }

  public record Code(
      Long tableId, String tableCode, String path, String version, String imageBase64) {}

  public synchronized Code generate(Long id) {
    var table = tables.findById(id).orElseThrow(() -> new BusinessException("餐桌不存在或不属于当前餐厅"));
    if (!Integer.valueOf(1).equals(table.getStatus())) throw new BusinessException("请先启用餐桌再生成餐桌码");
    if (appId.isBlank() || secret.isBlank())
      throw new BusinessException("尚未配置微信小程序 AppID 与 AppSecret，请联系管理员");
    if (!Set.of("release", "trial", "develop").contains(version))
      throw new BusinessException("餐桌码版本配置错误");
    String path = path(table.getRestaurantId(), table.getTableCode());
    String key = version + ":" + path;
    String image = images.get(key);
    if (image == null) {
      try {
        byte[] bytes = null;
        for (int attempt = 0; attempt < 2; attempt++) {
          bytes =
              client
                  .post()
                  .uri("/wxa/getwxacode?access_token={token}", accessToken())
                  .contentType(MediaType.APPLICATION_JSON)
                  .body(gson.toJson(Map.of("path", path, "width", 860, "env_version", version)))
                  .retrieve()
                  .body(byte[].class);
          if (png(bytes)) break;
          JsonObject error =
              gson.fromJson(
                  new String(bytes == null ? new byte[0] : bytes, StandardCharsets.UTF_8),
                  JsonObject.class);
          int code = error != null && error.has("errcode") ? error.get("errcode").getAsInt() : -1;
          if (attempt == 0 && Set.of(40001, 40014, 42001).contains(code)) {
            token = null;
            continue;
          }
          throw new BusinessException("微信生成餐桌码失败（错误码 " + code + "），请检查发布版本、接口权限及服务器白名单");
        }
        if (!png(bytes)) throw new BusinessException("微信未返回有效餐桌码图片");
        image = Base64.getEncoder().encodeToString(bytes);
        if (images.size() >= 32) images.remove(images.keySet().iterator().next());
        images.put(key, image);
      } catch (BusinessException e) {
        throw e;
      } catch (Exception e) {
        // 不把上游 URL/异常原因透传或记录，避免 access_token 泄漏。
        throw new BusinessException("连接微信生成服务失败，请稍后重试");
      }
    }
    return new Code(id, table.getTableCode(), path, version, image);
  }

  static String path(Long restaurantId, String tableCode) {
    String path =
        "pages/index/index?restaurantId="
            + restaurantId
            + "&tableCode="
            + URLEncoder.encode(tableCode, StandardCharsets.UTF_8).replace("+", "%20");
    if (path.getBytes(StandardCharsets.UTF_8).length > 1024) throw new BusinessException("餐桌编号过长");
    return path;
  }

  private String accessToken() {
    if (token != null && System.currentTimeMillis() < tokenUntil) return token;
    String body =
        client
            .post()
            .uri("/cgi-bin/stable_token")
            .contentType(MediaType.APPLICATION_JSON)
            .body(
                gson.toJson(
                    Map.of(
                        "grant_type",
                        "client_credential",
                        "appid",
                        appId,
                        "secret",
                        secret,
                        "force_refresh",
                        false)))
            .retrieve()
            .body(String.class);
    JsonObject data = gson.fromJson(body, JsonObject.class);
    if (data == null || !data.has("access_token") || !data.has("expires_in"))
      throw new BusinessException("微信凭据获取失败，请检查 AppID、AppSecret 及服务器 IP 白名单");
    token = data.get("access_token").getAsString();
    tokenUntil =
        System.currentTimeMillis() + Math.max(0, data.get("expires_in").getAsLong() - 120) * 1000;
    return token;
  }

  static boolean png(byte[] data) {
    return data != null
        && data.length > 8
        && data.length <= 2_000_000
        && Arrays.equals(
            Arrays.copyOf(data, 8), new byte[] {(byte) 137, 80, 78, 71, 13, 10, 26, 10});
  }
}
