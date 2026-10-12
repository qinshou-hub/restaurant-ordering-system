package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.restaurant.backend.ocr.config.OcrProperties;
import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Makes exactly one paid-capable Tencent OCR request when explicitly enabled with
 * -Docr.liveTest=true. It is intentionally excluded from ordinary test runs.
 */
class TencentOcrProviderLiveSmokeTest {

  @Test
  @EnabledIfSystemProperty(named = "ocr.liveTest", matches = "true")
  void recognizesGeneratedChineseDishTextWithTencent() throws Exception {
    String secretId = System.getenv("TENCENTCLOUD_SECRET_ID");
    String secretKey = System.getenv("TENCENTCLOUD_SECRET_KEY");
    assertNotNull(secretId, "TENCENTCLOUD_SECRET_ID must be present in the test process");
    assertNotNull(secretKey, "TENCENTCLOUD_SECRET_KEY must be present in the test process");

    OcrProperties properties = new OcrProperties();
    properties.setTencentSecretId(secretId);
    properties.setTencentSecretKey(secretKey);
    properties.setTencentRegion(System.getenv().getOrDefault("OCR_TENCENT_REGION", "ap-guangzhou"));

    List<OcrTextBlockVO> blocks =
        new TencentOcrProvider(properties).recognize(createTestPng(), "image/png");

    assertFalse(blocks.isEmpty(), "Tencent OCR returned no text for the generated sample");
    System.out.printf("Tencent OCR live smoke test succeeded: %d text block(s)%n", blocks.size());
  }

  private byte[] createTestPng() throws Exception {
    BufferedImage image = new BufferedImage(1000, 300, BufferedImage.TYPE_INT_RGB);
    Graphics2D graphics = image.createGraphics();
    try {
      graphics.setColor(Color.WHITE);
      graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
      graphics.setColor(Color.BLACK);
      graphics.setFont(new Font("Microsoft YaHei", Font.BOLD, 100));
      graphics.drawString("宫保鸡丁", 80, 190);
    } finally {
      graphics.dispose();
    }

    ByteArrayOutputStream output = new ByteArrayOutputStream();
    ImageIO.write(image, "png", output);
    return output.toByteArray();
  }
}
