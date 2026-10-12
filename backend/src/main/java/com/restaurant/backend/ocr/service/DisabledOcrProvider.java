package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import com.restaurant.backend.ocr.exception.OcrException;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class DisabledOcrProvider implements OcrProvider {

  @Override
  public String name() {
    return "disabled";
  }

  @Override
  public List<OcrTextBlockVO> recognize(byte[] imageBytes, String mediaType) {
    throw new OcrException(HttpStatus.SERVICE_UNAVAILABLE, "图片识别服务尚未配置");
  }
}
