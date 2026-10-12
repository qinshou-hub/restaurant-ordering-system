package com.restaurant.backend.ocr.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.tencentcloudapi.ocr.v20181119.models.Coord;
import com.tencentcloudapi.ocr.v20181119.models.TextDetection;
import java.util.List;
import org.junit.jupiter.api.Test;

class TencentOcrProviderBoundsTest {

  @Test
  void calculatesAxisAlignedBoundsFromOriginalImagePolygon() {
    assertArrayEquals(
        new int[] {10, 20, 30, 15},
        TencentOcrProvider.boundingBox(
            new Coord[] {point(10, 25), point(40, 20), point(38, 35), point(12, 34)}));
  }

  @Test
  void ignoresIncompletePolygonPointsAndReturnsNullForInvalidBounds() {
    assertNull(TencentOcrProvider.boundingBox(null));
    assertNull(TencentOcrProvider.boundingBox(new Coord[] {point(1, 1)}));
    assertNull(TencentOcrProvider.boundingBox(new Coord[] {point(4, 4), point(4, 4)}));
  }

  @Test
  void joinsLinesFromTheSameTencentParagraphAndUnionsTheirBounds() {
    assertEquals(1, TencentOcrProvider.paragraphNumber("{\"Parag\":{\"ParagNo\":1}}"));
    List<com.restaurant.backend.ocr.dto.OcrTextBlockVO> blocks =
        TencentOcrProvider.mergeParagraphLines(
            new TextDetection[] {
              line("宫保鸡丁是一道", 5, 20, 10, 90, 20),
              line("经典川菜，口味鲜香。", 5, 20, 34, 130, 20),
              line("适合搭配米饭。", 5, 20, 58, 110, 20)
            });

    assertEquals(1, blocks.size());
    assertEquals("宫保鸡丁是一道\n经典川菜，口味鲜香。\n适合搭配米饭。", blocks.get(0).text());
    assertEquals("宫保鸡丁是一道经典川菜，口味鲜香。适合搭配米饭。", blocks.get(0).fillText());
    assertArrayEquals(
        new Integer[] {20, 10, 130, 68},
        new Integer[] {
          blocks.get(0).x(), blocks.get(0).y(), blocks.get(0).width(), blocks.get(0).height()
        });
  }

  @Test
  void keepsSeparateParagraphsAndPreservesWrappedEnglishLineBreaks() {
    List<com.restaurant.backend.ocr.dto.OcrTextBlockVO> blocks =
        TencentOcrProvider.mergeParagraphLines(
            new TextDetection[] {
              line("Fresh menu", 1, 10, 10, 80, 18),
              line("description", 1, 10, 32, 78, 18),
              line("New item", 2, 10, 60, 70, 18)
            });

    assertEquals(2, blocks.size());
    assertEquals("Fresh menu\ndescription", blocks.get(0).text());
    assertEquals("Fresh menu description", blocks.get(0).fillText());
    assertEquals("New item", blocks.get(1).text());
    assertEquals("New item", blocks.get(1).fillText());
  }

  @Test
  void doesNotMergeSameParagraphItemsOnOneRowOrWithDifferentFontHeights() {
    List<com.restaurant.backend.ocr.dto.OcrTextBlockVO> blocks =
        TencentOcrProvider.mergeParagraphLines(
            new TextDetection[] {
              line("宫保鸡丁", 7, 10, 10, 120, 48),
              line("[编辑]", 7, 145, 10, 65, 26),
              line("条目 讨论", 7, 10, 78, 120, 26)
            });

    assertEquals(3, blocks.size());
    assertEquals("宫保鸡丁", blocks.get(0).text());
    assertEquals("[编辑]", blocks.get(1).text());
    assertEquals("条目 讨论", blocks.get(2).text());
  }

  private TextDetection line(String text, int paragraph, long x, long y, long width, long height) {
    TextDetection detection = new TextDetection();
    detection.setDetectedText(text);
    detection.setConfidence(98L);
    detection.setAdvancedInfo("{\"Parag\":{\"ParagNo\":" + paragraph + "}}");
    detection.setPolygon(
        new Coord[] {
          point(x, y), point(x + width, y), point(x + width, y + height), point(x, y + height)
        });
    return detection;
  }

  private Coord point(long x, long y) {
    Coord point = new Coord();
    point.setX(x);
    point.setY(y);
    return point;
  }
}
