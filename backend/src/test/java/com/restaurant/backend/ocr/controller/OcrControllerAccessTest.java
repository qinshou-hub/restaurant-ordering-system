package com.restaurant.backend.ocr.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import com.restaurant.backend.ocr.service.MockOcrProvider;
import com.restaurant.backend.ocr.service.OcrImageValidator;
import com.restaurant.backend.ocr.service.OcrRecognitionService;
import com.restaurant.backend.ocr.service.OcrRequestRateLimiter;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class OcrControllerAccessTest {

  @Test
  void rejectsUnauthenticatedRequestWith401() {
    OcrController controller = controller();

    OcrException exception =
        assertThrows(OcrException.class, () -> controller.recognize(null, null));

    assertEquals(HttpStatus.UNAUTHORIZED, exception.getStatus());
  }

  @Test
  void rejectsCustomerWith403() {
    OcrController controller = controller();
    UsernamePasswordAuthenticationToken customer =
        new UsernamePasswordAuthenticationToken(
            "customer", "token", List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")));

    OcrException exception =
        assertThrows(OcrException.class, () -> controller.recognize(null, customer));

    assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());
  }

  @Test
  void allowsMerchantAndAdminToRecognize() {
    OcrController controller = enabledController();
    MockMultipartFile image =
        new MockMultipartFile(
            "image",
            "menu.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});

    var merchantResponse = controller.recognize(image, authentication("ROLE_MERCHANT"));
    var adminResponse = controller.recognize(image, authentication("ROLE_ADMIN"));

    assertEquals(HttpStatus.OK, merchantResponse.getStatusCode());
    assertEquals(HttpStatus.OK, adminResponse.getStatusCode());
    assertNotNull(merchantResponse.getHeaders().getFirst("X-Request-Id"));
    assertNotNull(adminResponse.getHeaders().getFirst("X-Request-Id"));
  }

  private OcrController controller() {
    OcrProperties properties = new OcrProperties();
    OcrRequestRateLimiter rateLimiter = new OcrRequestRateLimiter(properties);
    return new OcrController((OcrRecognitionService) null, rateLimiter);
  }

  private OcrController enabledController() {
    OcrProperties properties = new OcrProperties();
    properties.setEnabled(true);
    properties.setProvider("mock");
    OcrRecognitionService service =
        new OcrRecognitionService(
            properties, new OcrImageValidator(properties), List.of(new MockOcrProvider()));
    return new OcrController(service, new OcrRequestRateLimiter(properties));
  }

  private UsernamePasswordAuthenticationToken authentication(String authority) {
    return new UsernamePasswordAuthenticationToken(
        authority.toLowerCase(), "token", List.of(new SimpleGrantedAuthority(authority)));
  }
}
