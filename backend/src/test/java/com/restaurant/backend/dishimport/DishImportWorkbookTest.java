package com.restaurant.backend.dishimport;

import static org.junit.jupiter.api.Assertions.*;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.exception.BusinessException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

class DishImportWorkbookTest {

  private final DishImportWorkbookParser parser = new DishImportWorkbookParser();

  @Test
  void templateHasExpectedHeadersAndInstructions() throws Exception {
    try (XSSFWorkbook workbook =
            new XSSFWorkbook(new ByteArrayInputStream(DishImportTemplate.create()))) {
      Sheet sheet = workbook.getSheet(DishImportTemplate.SHEET_NAME);
      assertNotNull(sheet);
      Row header = sheet.getRow(0);
      for (int index = 0; index < DishImportTemplate.COLUMNS.size(); index++) {
        assertEquals(DishImportTemplate.COLUMNS.get(index), header.getCell(index).getStringCellValue());
      }
      assertNull(sheet.getRow(1));
      assertNotNull(workbook.getSheet(DishImportTemplate.INSTRUCTIONS_SHEET_NAME));
    }
  }

  @Test
  void parsesValidRowsWithNumericAndTextPrices() throws Exception {
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 28.5, "微辣", "鸡肉鲜嫩", "", "NORMAL"},
            new Object[] {"凉菜", "拍黄瓜", "12.00", "", "", "https://example.test/a.png", null});
    MockMultipartFile upload =
        new MockMultipartFile(
            "file",
            "菜品.xlsx",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
            file);

    DishImportParseResult result = parser.parse(upload);

    assertEquals(2, result.totalRows());
    assertTrue(result.errors().isEmpty());
    assertEquals(2, result.rows().size());
    DishImportRow first = result.rows().get(0);
    assertEquals(2, first.rowNumber());
    assertEquals("川菜", first.categoryName());
    assertEquals("宫保鸡丁", first.dishName());
    assertEquals(28.5, first.price());
    assertEquals("微辣", first.description());
    assertEquals(DishType.NORMAL, first.dishType());
    DishImportRow second = result.rows().get(1);
    assertEquals(3, second.rowNumber());
    assertEquals("凉菜", second.categoryName());
    assertEquals(12.0, second.price());
    assertNull(second.description());
    assertEquals(DishType.NORMAL, second.dishType());
  }

  @Test
  void collectsAllRowErrorsAndDuplicatesWithoutLosingRowNumbers() throws Exception {
    byte[] file =
        workbook(
            DishImportTemplate.COLUMNS.toArray(String[]::new),
            new Object[] {"川菜", "宫保鸡丁", 28, "", "", "", "NORMAL"},
            new Object[] {"川菜", "", 20, "", "", "", ""},
            new Object[] {"凉菜", "拍黄瓜", "abc", "", "", "", ""},
            new Object[] {"川菜", "宫保鸡丁", 30, "", "", "", ""});
    MockMultipartFile upload =
        new MockMultipartFile("file", "errors.xlsx", null, file);

    DishImportParseResult result = parser.parse(upload);

    assertEquals(4, result.totalRows());
    assertEquals(1, result.rows().size());
    assertEquals(3, result.errors().size());
    assertTrue(
        result.errors().stream()
            .anyMatch(
                error ->
                    error.row() == 3
                        && DishImportTemplate.DISH.equals(error.column())
                        && error.message().contains("不能为空")));
    assertTrue(
        result.errors().stream()
            .anyMatch(
                error ->
                    error.row() == 4
                        && DishImportTemplate.PRICE.equals(error.column())
                        && error.message().contains("有效数字")));
    assertTrue(
        result.errors().stream()
            .anyMatch(
                error ->
                    error.row() == 5
                        && DishImportTemplate.DISH.equals(error.column())
                        && error.message().contains("第2行")));
  }

  @Test
  void rejectsInvalidFormatMissingSheetAndEmptyData() throws Exception {
    MockMultipartFile wrongExtension =
        new MockMultipartFile("file", "dishes.xls", null, new byte[] {1, 2, 3});
    assertThrows(BusinessException.class, () -> parser.parse(wrongExtension));

    byte[] wrongSheet;
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      workbook.createSheet("Sheet1").createRow(0).createCell(0).setCellValue("分类名称");
      workbook.write(output);
      wrongSheet = output.toByteArray();
    }
    MockMultipartFile missingSheet =
        new MockMultipartFile("file", "missing.xlsx", null, wrongSheet);
    assertThrows(BusinessException.class, () -> parser.parse(missingSheet));

    byte[] empty = workbook(DishImportTemplate.COLUMNS.toArray(String[]::new));
    MockMultipartFile emptyUpload = new MockMultipartFile("file", "empty.xlsx", null, empty);
    assertThrows(BusinessException.class, () -> parser.parse(emptyUpload));
  }

  private byte[] workbook(String[] header, Object[]... rows) throws Exception {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet(DishImportTemplate.SHEET_NAME);
      Row headerRow = sheet.createRow(0);
      for (int index = 0; index < header.length; index++) {
        headerRow.createCell(index).setCellValue(header[index]);
      }
      for (int rowIndex = 0; rowIndex < rows.length; rowIndex++) {
        Row row = sheet.createRow(rowIndex + 1);
        ArrayList<Object> values = new ArrayList<>(Arrays.asList(rows[rowIndex]));
        for (int column = 0; column < values.size(); column++) {
          Object value = values.get(column);
          if (value instanceof Number number) {
            row.createCell(column).setCellValue(number.doubleValue());
          } else if (value instanceof String text) {
            row.createCell(column).setCellValue(text);
          }
        }
      }
      workbook.write(output);
      return output.toByteArray();
    }
  }
}
