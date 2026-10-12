package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.dto.OcrRecognitionVO;
import com.restaurant.backend.ocr.exception.OcrException;
import com.restaurant.backend.ocr.exception.OcrProviderTimeoutException;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

class OcrRecognitionServiceTest {

  private OcrProperties properties;
  private OcrRecognitionService service;
  private MockMultipartFile validJpeg;

  @BeforeEach
  void setUp() {
    properties = new OcrProperties();
    OcrImageValidator validator = new OcrImageValidator(properties);
    service =
        new OcrRecognitionService(
            properties, validator, List.of(new DisabledOcrProvider(), new MockOcrProvider()));
    validJpeg =
        new MockMultipartFile(
            "image",
            "menu.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00});
  }

  @Test
  void featureIsUnavailableByDefault() {
    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
    assertNotNull(exception.getRequestId());
  }

  @Test
  void mockProviderReturnsDeterministicBlocksWhenExplicitlyEnabled() {
    properties.setEnabled(true);
    properties.setProvider("mock");

    OcrRecognitionVO result = service.recognize(validJpeg);

    assertNotNull(result.requestId());
    assertFalse(result.blocks().isEmpty());
    assertEquals("麻婆豆腐", result.blocks().getFirst().text());
  }

  @Test
  void unknownProviderReturns503() {
    properties.setEnabled(true);
    properties.setProvider("not-configured");

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.getStatus());
  }

  @Test
  void emptyRecognitionResultReturns422() {
    properties.setEnabled(true);
    properties.setProvider("empty");
    OcrProvider emptyProvider = provider("empty", List.of(), false);
    service =
        new OcrRecognitionService(
            properties, new OcrImageValidator(properties), List.of(emptyProvider));

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
  }

  @Test
  void rejectsTooManyTextBlocks() {
    properties.setEnabled(true);
    properties.setProvider("many-blocks");
    properties.setMaxTextBlocks(1);
    OcrProvider manyBlocks =
        provider(
            "many-blocks",
            List.of(
                new com.restaurant.backend.ocr.dto.OcrTextBlockVO(0, "菜品一", 0.9),
                new com.restaurant.backend.ocr.dto.OcrTextBlockVO(1, "菜品二", 0.9)),
            false);
    service =
        new OcrRecognitionService(
            properties, new OcrImageValidator(properties), List.of(manyBlocks));

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
  }

  @Test
  void rejectsExcessiveTotalRecognizedText() {
    properties.setEnabled(true);
    properties.setProvider("long-text");
    properties.setMaxTotalTextCharacters(5);
    OcrProvider longText =
        provider(
            "long-text",
            List.of(new com.restaurant.backend.ocr.dto.OcrTextBlockVO(0, "麻婆豆腐介绍文字", 0.9)),
            false);
    service =
        new OcrRecognitionService(properties, new OcrImageValidator(properties), List.of(longText));

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
  }

  @Test
  void ignoresNullAndBlankProviderBlocks() {
    properties.setEnabled(true);
    properties.setProvider("invalid-blocks");
    OcrProvider invalidBlocks =
        provider(
            "invalid-blocks",
            Arrays.asList(null, new com.restaurant.backend.ocr.dto.OcrTextBlockVO(0, "  ", 0.0)),
            false);
    service =
        new OcrRecognitionService(
            properties, new OcrImageValidator(properties), List.of(invalidBlocks));

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.UNPROCESSABLE_ENTITY, exception.getStatus());
  }

  @Test
  void providerTimeoutReturns504() {
    properties.setEnabled(true);
    properties.setProvider("timeout");
    OcrProvider timeoutProvider = provider("timeout", List.of(), true);
    service =
        new OcrRecognitionService(
            properties, new OcrImageValidator(properties), List.of(timeoutProvider));

    OcrException exception = assertThrows(OcrException.class, () -> service.recognize(validJpeg));

    assertEquals(HttpStatus.GATEWAY_TIMEOUT, exception.getStatus());
  }

  private OcrProvider provider(
      String name, List<com.restaurant.backend.ocr.dto.OcrTextBlockVO> blocks, boolean timeout) {
    return new OcrProvider() {
      @Override
      public String name() {
        return name;
      }

      @Override
      public List<com.restaurant.backend.ocr.dto.OcrTextBlockVO> recognize(
          byte[] imageBytes, String mediaType) {
        if (timeout) {
          throw new OcrProviderTimeoutException("timeout", null);
        }
        return blocks;
      }
    };
  }
}
