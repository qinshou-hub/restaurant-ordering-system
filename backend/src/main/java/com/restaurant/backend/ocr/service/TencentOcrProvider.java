package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import com.restaurant.backend.ocr.exception.OcrException;
import com.restaurant.backend.ocr.exception.OcrProviderTimeoutException;
import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.ocr.v20181119.OcrClient;
import com.tencentcloudapi.ocr.v20181119.models.Coord;
import com.tencentcloudapi.ocr.v20181119.models.GeneralBasicOCRRequest;
import com.tencentcloudapi.ocr.v20181119.models.GeneralBasicOCRResponse;
import com.tencentcloudapi.ocr.v20181119.models.TextDetection;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class TencentOcrProvider implements OcrProvider {

  private static final Logger LOGGER = LoggerFactory.getLogger(TencentOcrProvider.class);
  private static final Pattern PARAGRAPH_NUMBER_PATTERN = Pattern.compile("ParagNo[^0-9]*(\\d+)");

  private final OcrProperties properties;

  public TencentOcrProvider(OcrProperties properties) {
    this.properties = properties;
  }

  @Override
  public String name() {
    return "tencent";
  }

  @Override
  public List<OcrTextBlockVO> recognize(byte[] imageBytes, String mediaType) {
    String secretId = properties.getTencentSecretId();
    String secretKey = properties.getTencentSecretKey();
    if (isBlank(secretId) || isBlank(secretKey)) {
      throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "腾讯云 OCR 凭据未配置");
    }

    String region =
        isBlank(properties.getTencentRegion())
            ? "ap-guangzhou"
            : properties.getTencentRegion().trim();
    Credential credential = new Credential(secretId.trim(), secretKey.trim());
    OcrClient client = new OcrClient(credential, region);
    GeneralBasicOCRRequest request = new GeneralBasicOCRRequest();
    request.setImageBase64(Base64.getEncoder().encodeToString(imageBytes));
    request.setLanguageType("zh");

    try {
      GeneralBasicOCRResponse response = client.GeneralBasicOCR(request);
      TextDetection[] detections = response.getTextDetections();
      if (detections == null || detections.length == 0) {
        return List.of();
      }

      return mergeParagraphLines(detections);
    } catch (TencentCloudSDKException exception) {
      if (containsTimeout(exception)) {
        LOGGER.warn(
            "Tencent OCR timed out; requestId={}, exceptionType={}, rootCauseType={}",
            exception.getRequestId(),
            exception.getClass().getSimpleName(),
            rootCause(exception).getClass().getSimpleName());
        throw new OcrProviderTimeoutException("Tencent OCR request timed out", exception);
      }
      // 仅记录供应商错误码和请求 ID；不记录凭据或供应商原始错误文本。
      LOGGER.warn(
          "Tencent OCR request failed; errorCode={}, requestId={}, exceptionType={}, rootCauseType={}",
          exception.getErrorCode(),
          exception.getRequestId(),
          exception.getClass().getSimpleName(),
          rootCause(exception).getClass().getSimpleName());
      if ("FailedOperation.UnOpenError".equals(exception.getErrorCode())) {
        throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "腾讯云文字识别服务尚未开通，请在腾讯云 OCR 控制台开通后重试");
      }
      // 不把供应商原始错误回传给小程序，避免暴露账户和调用细节。
      throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "腾讯云 OCR 暂时不可用");
    }
  }

  /** Joins adjacent OCR lines that Tencent identifies as belonging to one paragraph. */
  static List<OcrTextBlockVO> mergeParagraphLines(TextDetection[] detections) {
    if (detections == null || detections.length == 0) {
      return List.of();
    }
    List<List<TextDetection>> paragraphs = new ArrayList<>();
    Integer previousParagraph = null;
    for (TextDetection detection : detections) {
      if (detection == null
          || detection.getDetectedText() == null
          || detection.getDetectedText().isBlank()) {
        continue;
      }
      Integer paragraphNumber = paragraphNumber(detection.getAdvancedInfo());
      List<TextDetection> currentGroup =
          paragraphs.isEmpty() ? null : paragraphs.get(paragraphs.size() - 1);
      if (paragraphNumber != null
          && paragraphNumber.equals(previousParagraph)
          && currentGroup != null
          && canMergeAsNextLine(currentGroup.get(currentGroup.size() - 1), detection)) {
        currentGroup.add(detection);
      } else {
        List<TextDetection> paragraph = new ArrayList<>();
        paragraph.add(detection);
        paragraphs.add(paragraph);
      }
      previousParagraph = paragraphNumber;
    }

    List<OcrTextBlockVO> blocks = new ArrayList<>(paragraphs.size());
    for (List<TextDetection> paragraph : paragraphs) {
      StringBuilder text = new StringBuilder();
      StringBuilder fillText = new StringBuilder();
      List<Coord> polygon = new ArrayList<>();
      double confidenceTotal = 0;
      int confidenceCount = 0;
      for (TextDetection line : paragraph) {
        String lineText = line.getDetectedText().trim();
        if (text.length() > 0) {
          text.append('\n');
        }
        text.append(lineText);
        if (fillText.length() > 0
            && !lineText.isEmpty()
            && needsAsciiWordSpace(fillText.charAt(fillText.length() - 1), lineText.charAt(0))) {
          fillText.append(' ');
        }
        fillText.append(lineText);
        if (line.getPolygon() != null) {
          for (Coord point : line.getPolygon()) {
            if (point != null) {
              polygon.add(point);
            }
          }
        }
        if (line.getConfidence() != null) {
          confidenceTotal += line.getConfidence().doubleValue();
          confidenceCount++;
        }
      }
      int[] bounds = boundingBox(polygon.toArray(Coord[]::new));
      double confidence =
          confidenceCount == 0
              ? 0
              : Math.max(0, Math.min(1, confidenceTotal / confidenceCount / 100.0));
      blocks.add(
          new OcrTextBlockVO(
              blocks.size(),
              text.toString(),
              confidence,
              bounds == null ? null : bounds[0],
              bounds == null ? null : bounds[1],
              bounds == null ? null : bounds[2],
              bounds == null ? null : bounds[3],
              fillText.toString()));
    }
    return List.copyOf(blocks);
  }

  private static boolean needsAsciiWordSpace(char previous, char next) {
    return isAsciiWordCharacter(previous) && isAsciiWordCharacter(next);
  }

  private static boolean isAsciiWordCharacter(char character) {
    return character >= 'A' && character <= 'Z'
        || character >= 'a' && character <= 'z'
        || character >= '0' && character <= '9';
  }

  static Integer paragraphNumber(String advancedInfo) {
    if (advancedInfo == null || advancedInfo.isBlank()) {
      return null;
    }
    Matcher matcher = PARAGRAPH_NUMBER_PATTERN.matcher(advancedInfo);
    if (!matcher.find()) {
      return null;
    }
    try {
      return Integer.valueOf(matcher.group(1));
    } catch (NumberFormatException ignored) {
      return null;
    }
  }

  private static boolean canMergeAsNextLine(TextDetection previous, TextDetection current) {
    int[] previousBounds = boundingBox(previous.getPolygon());
    int[] currentBounds = boundingBox(current.getPolygon());
    if (previousBounds == null || currentBounds == null) {
      return false;
    }
    int previousHeight = previousBounds[3];
    int currentHeight = currentBounds[3];
    if (previousHeight <= 0 || currentHeight <= 0) {
      return false;
    }

    double heightRatio =
        Math.max(previousHeight, currentHeight) / (double) Math.min(previousHeight, currentHeight);
    int verticalGap = currentBounds[1] - (previousBounds[1] + previousHeight);
    int referenceHeight = Math.max(previousHeight, currentHeight);

    // Same-line items overlap vertically; headings and body lines often have
    // noticeably different font heights or paragraph spacing. Keep those apart.
    return heightRatio <= 1.45
        && verticalGap >= -referenceHeight / 4
        && verticalGap <= referenceHeight * 0.8;
  }

  /** Returns the axis-aligned bounds of Tencent's polygon in original-image pixels. */
  static int[] boundingBox(Coord[] polygon) {
    if (polygon == null || polygon.length < 2) {
      return null;
    }
    long minX = Long.MAX_VALUE;
    long minY = Long.MAX_VALUE;
    long maxX = Long.MIN_VALUE;
    long maxY = Long.MIN_VALUE;
    for (Coord point : polygon) {
      if (point == null || point.getX() == null || point.getY() == null) {
        continue;
      }
      minX = Math.min(minX, point.getX());
      minY = Math.min(minY, point.getY());
      maxX = Math.max(maxX, point.getX());
      maxY = Math.max(maxY, point.getY());
    }
    if (minX == Long.MAX_VALUE || maxX <= minX || maxY <= minY) {
      return null;
    }
    return new int[] {
      safeCoordinate(minX),
      safeCoordinate(minY),
      safeCoordinate(maxX - minX),
      safeCoordinate(maxY - minY)
    };
  }

  private static int safeCoordinate(long value) {
    return (int) Math.max(0, Math.min(Integer.MAX_VALUE, value));
  }

  private boolean isBlank(String value) {
    return value == null || value.isBlank();
  }

  private boolean containsTimeout(Throwable error) {
    Throwable current = error;
    while (current != null) {
      if (current instanceof SocketTimeoutException
          || current.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("timeout")) {
        return true;
      }
      current = current.getCause();
    }
    return false;
  }

  private Throwable rootCause(Throwable error) {
    Throwable current = error;
    int depth = 0;
    while (current.getCause() != null && current.getCause() != current && depth++ < 16) {
      current = current.getCause();
    }
    return current;
  }
}
