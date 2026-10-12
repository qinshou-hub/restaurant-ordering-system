package com.restaurant.backend.ocr.dto;

public record OcrTextBlockVO(
    int index,
    String text,
    double confidence,
    Integer x,
    Integer y,
    Integer width,
    Integer height,
    String fillText) {

  public OcrTextBlockVO(
      int index,
      String text,
      double confidence,
      Integer x,
      Integer y,
      Integer width,
      Integer height) {
    this(index, text, confidence, x, y, width, height, text);
  }

  public OcrTextBlockVO(int index, String text, double confidence) {
    this(index, text, confidence, null, null, null, null, text);
  }
}
