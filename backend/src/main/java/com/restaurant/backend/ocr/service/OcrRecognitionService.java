package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.dto.OcrRecognitionVO;
import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import com.restaurant.backend.ocr.exception.OcrException;
import com.restaurant.backend.ocr.exception.OcrProviderTimeoutException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class OcrRecognitionService {

  private final OcrProperties properties;
  private final OcrImageValidator imageValidator;
  private final Map<String, OcrProvider> providers;

  public OcrRecognitionService(
      OcrProperties properties, OcrImageValidator imageValidator, List<OcrProvider> providers) {
    this.properties = properties;
    this.imageValidator = imageValidator;
    this.providers =
        providers.stream()
            .collect(
                Collectors.toUnmodifiableMap(
                    provider -> provider.name().toLowerCase(Locale.ROOT), Function.identity()));
  }

  public OcrRecognitionVO recognize(MultipartFile file) {
    String requestId = UUID.randomUUID().toString();
    if (!properties.isEnabled()) {
      throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "图片识别功能当前未开启", requestId);
    }

    String providerName =
        properties.getProvider() == null
            ? "disabled"
            : properties.getProvider().trim().toLowerCase(Locale.ROOT);
    OcrProvider provider = providers.get(providerName);
    if (provider == null) {
      throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "图片识别服务配置无效", requestId);
    }

    OcrImageValidator.ValidatedOcrImage image = imageValidator.validate(file);
    List<OcrTextBlockVO> blocks;
    try {
      blocks = provider.recognize(image.bytes(), image.mediaType());
    } catch (OcrProviderTimeoutException exception) {
      throw new OcrException(HttpStatus.GATEWAY_TIMEOUT, "图片识别服务响应超时", requestId);
    } catch (OcrException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "图片识别服务暂时不可用", requestId);
    }
    if (blocks == null || blocks.isEmpty()) {
      throw new OcrException(HttpStatus.UNPROCESSABLE_ENTITY, "图片中未识别到文字", requestId);
    }
    List<OcrTextBlockVO> validBlocks =
        blocks.stream()
            .filter(Objects::nonNull)
            .filter(block -> block.text() != null && !block.text().isBlank())
            .toList();
    if (validBlocks.isEmpty()) {
      throw new OcrException(HttpStatus.UNPROCESSABLE_ENTITY, "图片中未识别到文字", requestId);
    }
    int maxBlocks = Math.max(1, properties.getMaxTextBlocks());
    if (validBlocks.size() > maxBlocks) {
      throw new OcrException(HttpStatus.UNPROCESSABLE_ENTITY, "识别结果过多，请缩小图片识别范围后重试", requestId);
    }
    long totalCharacters = validBlocks.stream().mapToLong(block -> block.text().length()).sum();
    int maxTotalCharacters = Math.max(1, properties.getMaxTotalTextCharacters());
    if (totalCharacters > maxTotalCharacters) {
      throw new OcrException(HttpStatus.UNPROCESSABLE_ENTITY, "识别文字过长，请缩小图片识别范围后重试", requestId);
    }
    return new OcrRecognitionVO(requestId, validBlocks);
  }
}
