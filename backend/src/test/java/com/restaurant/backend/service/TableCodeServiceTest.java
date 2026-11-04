package com.restaurant.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.restaurant.backend.entity.RestaurantTable;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.RestaurantTableRepository;
import java.util.Optional;
import org.junit.jupiter.api.*;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TableCodeServiceTest {
  RestaurantTableRepository tables;
  TableCodeService service;
  MockRestServiceServer server;
  RestaurantTable table;
  static final byte[] PNG = {(byte) 137, 80, 78, 71, 13, 10, 26, 10, 0};

  @BeforeEach
  void setup() {
    tables = mock(RestaurantTableRepository.class);
    table = new RestaurantTable();
    table.setId(7L);
    table.setRestaurantId(3L);
    table.setTableCode("A01");
    table.setStatus(1);
    when(tables.findById(7L)).thenReturn(Optional.of(table));
    var builder = RestClient.builder().baseUrl("https://api.weixin.qq.com");
    server = MockRestServiceServer.bindTo(builder).build();
    service = new TableCodeService(tables, "app", "secret", "release", builder.build());
  }

  void token(String value) {
    server
        .expect(requestTo("https://api.weixin.qq.com/cgi-bin/stable_token"))
        .andExpect(
            content()
                .json(
                    "{\"grant_type\":\"client_credential\",\"appid\":\"app\",\"secret\":\"secret\",\"force_refresh\":false}"))
        .andRespond(
            withSuccess(
                "{\"access_token\":\"" + value + "\",\"expires_in\":7200}",
                MediaType.APPLICATION_JSON));
  }

  @Test
  void generatesScopedPathAndCachesImageButRechecksTable() {
    token("one");
    server
        .expect(requestTo("https://api.weixin.qq.com/wxa/getwxacode?access_token=one"))
        .andExpect(
            content()
                .json(
                    "{\"path\":\"pages/index/index?restaurantId=3&tableCode=A01\",\"width\":860,\"env_version\":\"release\"}"))
        .andRespond(withSuccess(PNG, MediaType.IMAGE_PNG));
    var result = service.generate(7L);
    assertArrayEquals(PNG, java.util.Base64.getDecoder().decode(result.imageBase64()));
    assertEquals(result, service.generate(7L));
    table.setStatus(0);
    assertThrows(BusinessException.class, () -> service.generate(7L));
    server.verify();
  }

  @Test
  void missingForeignOrDisabledTableNeverCallsWechat() {
    assertThrows(BusinessException.class, () -> service.generate(8L));
    table.setStatus(0);
    assertThrows(BusinessException.class, () -> service.generate(7L));
    server.verify();
  }

  @Test
  void wechatErrorIsNotSavedAsImageOrLeaked() {
    token("one");
    server
        .expect(requestTo("https://api.weixin.qq.com/wxa/getwxacode?access_token=one"))
        .andRespond(
            withSuccess(
                "{\"errcode\":45009,\"errmsg\":\"private detail\"}", MediaType.APPLICATION_JSON));
    var error = assertThrows(BusinessException.class, () -> service.generate(7L));
    assertTrue(error.getMessage().contains("45009"));
    assertFalse(error.getMessage().contains("private detail"));
    server.verify();
  }

  @Test
  void expiredTokenRetriesOnlyOnce() {
    token("one");
    server
        .expect(requestTo("https://api.weixin.qq.com/wxa/getwxacode?access_token=one"))
        .andRespond(withSuccess("{\"errcode\":40001}", MediaType.APPLICATION_JSON));
    token("two");
    server
        .expect(requestTo("https://api.weixin.qq.com/wxa/getwxacode?access_token=two"))
        .andRespond(withSuccess(PNG, MediaType.IMAGE_PNG));
    assertNotNull(service.generate(7L).imageBase64());
    server.verify();
  }

  @Test
  void pathEscapesParametersAndConfigurationFailsClosed() {
    assertTrue(TableCodeService.path(3L, "桌 &一").contains("%26"));
    var missing = new TableCodeService(tables, "", "", "release", RestClient.create());
    assertThrows(BusinessException.class, () -> missing.generate(7L));
    assertFalse(TableCodeService.png("{\"errcode\":0}".getBytes()));
  }
}
