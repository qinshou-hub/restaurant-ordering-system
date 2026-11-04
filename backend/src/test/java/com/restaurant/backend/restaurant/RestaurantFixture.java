package com.restaurant.backend.restaurant;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.restaurant.backend.entity.RestaurantConfig;
import com.restaurant.backend.repository.RestaurantConfigRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/** 旧单店回归用例显式选定测试餐厅；生产逻辑没有默认餐厅回退。 */
public abstract class RestaurantFixture {
  @Autowired JdbcTemplate fixtureJdbc;
  @Autowired RestaurantConfigRepository fixtureConfigs;
  @Autowired WebApplicationContext fixtureWeb;

  @BeforeEach
  void restaurantFixture() throws Exception {
    RestaurantContext.set(1L);
    if (fixtureJdbc.queryForObject("select count(*) from \"restaurant\" where \"id\"=1", Long.class)
        == 0)
      fixtureJdbc.update(
          "insert into \"restaurant\" (\"id\",\"name\",\"status\",\"create_time\") values (1,'回归测试餐厅',1,CURRENT_TIMESTAMP)");
    if (!fixtureConfigs.existsById(1L)) {
      RestaurantConfig c = new RestaurantConfig();
      c.setId(1L);
      c.setOrderMode(1);
      fixtureConfigs.saveAndFlush(c);
    }
    try {
      var field = getClass().getDeclaredField("mvc");
      field.setAccessible(true);
      field.set(
          this,
          MockMvcBuilders.webAppContextSetup(fixtureWeb)
              .defaultRequest(get("/").header("X-Restaurant-Id", "1"))
              .apply(springSecurity())
              .build());
    } catch (NoSuchFieldException ignored) {
      /* 直接业务层回归无需 HTTP 默认头。 */
    }
  }

  @AfterEach
  void clearRestaurantFixture() {
    RestaurantContext.set(null);
  }
}
