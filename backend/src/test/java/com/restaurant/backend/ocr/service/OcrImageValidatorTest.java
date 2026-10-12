package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

class OcrImageValidatorTest {

  private OcrProperties properties;
  private OcrImageValidator validator;

  @BeforeEach
  void setUp() {
    properties = new OcrProperties();
    validator = new OcrImageValidator(properties);
  }

  @Test
  void acceptsPngWhenExtensionContentTypeAndSignatureMatch() {
    byte[] png = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x01};
    MockMultipartFile file = new MockMultipartFile("image", "menu.png", "image/png", png);

    OcrImageValidator.ValidatedOcrImage result = validator.validate(file);

    assertEquals("image/png", result.mediaType());
    assertArrayEquals(png, result.bytes());
  }

  @Test
  void rejectsSpoofedImageContent() {
    MockMultipartFile file =
        new MockMultipartFile("image", "menu.jpg", "image/jpeg", "not-an-image".getBytes());

    OcrException exception = assertThrows(OcrException.class, () -> validator.validate(file));

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
  }

  @Test
  void rejectsEmptyFile() {
    MockMultipartFile file = new MockMultipartFile("image", "menu.jpg", "image/jpeg", new byte[0]);

    OcrException exception = assertThrows(OcrException.class, () -> validator.validate(file));

    assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
  }

  @Test
  void rejectsOversizedImageWith413() {
    properties.setMaxFileSize(3);
    MockMultipartFile file =
        new MockMultipartFile(
            "image",
            "menu.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});

    OcrException exception = assertThrows(OcrException.class, () -> validator.validate(file));

    assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, exception.getStatus());
  }
}
