package com.restaurant.backend.ocr.service;

import com.restaurant.backend.ocr.dto.OcrTextBlockVO;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class MockOcrProvider implements OcrProvider {

  @Override
  public String name() {
    return "mock";
  }

  @Override
  public List<OcrTextBlockVO> recognize(byte[] imageBytes, String mediaType) {
    return List.of(
        new OcrTextBlockVO(0, "麻婆豆腐", 0.99),
        new OcrTextBlockVO(1, "川菜", 0.98),
        new OcrTextBlockVO(2, "麻辣鲜香，经典川味", 0.96),
        new OcrTextBlockVO(3, "精选豆腐与肉末烹制，口感嫩滑，适合喜欢麻辣口味的顾客。", 0.94));
  }
}
