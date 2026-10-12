package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import java.util.List;

public interface OcrProvider {

  String name();

  List<OcrTextBlockVO> recognize(byte[] imageBytes, String mediaType);
}
