package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.exception.OcrException;
import java.io.IOException;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Component
public class OcrImageValidator {

  private static final Set<String> ALLOWED_EXTENSIONS = Set.of("png", "jpg", "jpeg");
  private static final Set<String> ALLOWED_MEDIA_TYPES = Set.of("image/png", "image/jpeg");
  private static final byte[] PNG_SIGNATURE = {
    (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
  };

  private final OcrProperties properties;

  public OcrImageValidator(OcrProperties properties) {
    this.properties = properties;
  }

  public ValidatedOcrImage validate(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new OcrException(HttpStatus.BAD_REQUEST, "请选择需要识别的图片");
    }
    if (file.getSize() > properties.getMaxFileSize()) {
      throw new OcrException(HttpStatus.PAYLOAD_TOO_LARGE, "图片大小不能超过 5MB");
    }

    String extension = extensionOf(file.getOriginalFilename());
    if (!ALLOWED_EXTENSIONS.contains(extension)) {
      throw new OcrException(HttpStatus.BAD_REQUEST, "仅支持 PNG、JPG、JPEG 图片");
    }

    String mediaType = normalizeMediaType(file.getContentType());
    if (!ALLOWED_MEDIA_TYPES.contains(mediaType)) {
      throw new OcrException(HttpStatus.BAD_REQUEST, "图片类型与接口要求不符");
    }

    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException exception) {
      throw new OcrException(HttpStatus.BAD_REQUEST, "无法读取上传的图片");
    }

    boolean signatureMatches =
        "image/png".equals(mediaType) ? hasPrefix(bytes, PNG_SIGNATURE) : isJpeg(bytes);
    if (!signatureMatches) {
      throw new OcrException(HttpStatus.BAD_REQUEST, "图片内容与文件类型不一致");
    }
    return new ValidatedOcrImage(bytes, mediaType);
  }

  private String extensionOf(String filename) {
    if (filename == null) {
      return "";
    }
    int dot = filename.lastIndexOf('.');
    return dot < 0 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
  }

  private String normalizeMediaType(String mediaType) {
    return mediaType == null ? "" : mediaType.toLowerCase(Locale.ROOT).trim();
  }

  private boolean hasPrefix(byte[] bytes, byte[] expected) {
    if (bytes.length < expected.length) {
      return false;
    }
    for (int index = 0; index < expected.length; index++) {
      if (bytes[index] != expected[index]) {
        return false;
      }
    }
    return true;
  }

  private boolean isJpeg(byte[] bytes) {
    return bytes.length >= 4
        && bytes[0] == (byte) 0xFF
        && bytes[1] == (byte) 0xD8
        && bytes[2] == (byte) 0xFF;
  }

  public record ValidatedOcrImage(byte[] bytes, String mediaType) {}
}
