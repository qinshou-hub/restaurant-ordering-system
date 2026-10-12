package com.restaurant.backend.ocr.dto;

import java.util.List;

public record OcrRecognitionVO(String requestId, List<OcrTextBlockVO> blocks) {}
