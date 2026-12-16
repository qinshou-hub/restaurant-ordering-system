package com.restaurant.backend.dishimport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** 生成菜品批量导入模板；不包含示例数据行，避免示例被误导入。 */
public final class DishImportTemplate {

  public static final String SHEET_NAME = "菜品导入";
  public static final String INSTRUCTIONS_SHEET_NAME = "填写说明";
  public static final String CATEGORY = "分类名称";
  public static final String DISH = "菜品名称";
  public static final String PRICE = "价格";
  public static final String DESCRIPTION = "简介";
  public static final String DETAIL_DESCRIPTION = "详细描述";
  public static final String IMAGE_URL = "图片地址";
  public static final String DISH_TYPE = "菜品类型";
  public static final List<String> COLUMNS =
      List.of(CATEGORY, DISH, PRICE, DESCRIPTION, DETAIL_DESCRIPTION, IMAGE_URL, DISH_TYPE);
  public static final List<String> REQUIRED_COLUMNS = List.of(CATEGORY, DISH, PRICE);
  public static final int MAX_DATA_ROWS = 1000;
  public static final long MAX_FILE_BYTES = 5L * 1024 * 1024;

  private DishImportTemplate() {}

  public static byte[] create() {
    try (XSSFWorkbook workbook = new XSSFWorkbook();
        ByteArrayOutputStream output = new ByteArrayOutputStream()) {
      Sheet sheet = workbook.createSheet(SHEET_NAME);
      Row header = sheet.createRow(0);
      CellStyle headerStyle = headerStyle(workbook);
      int[] widths = {18, 28, 14, 32, 48, 36, 16};
      for (int index = 0; index < COLUMNS.size(); index++) {
        Cell cell = header.createCell(index);
        cell.setCellValue(COLUMNS.get(index));
        cell.setCellStyle(headerStyle);
        sheet.setColumnWidth(index, widths[index] * 256);
      }
      sheet.createFreezePane(0, 1);

      Sheet instructions = workbook.createSheet(INSTRUCTIONS_SHEET_NAME);
      String[] lines = {
        "菜品批量导入填写说明",
        "1. 请在“菜品导入”工作表第2行起逐行填写，不要修改表头名称或调整列含义。",
        "2. 分类名称、菜品名称、价格为必填项；分类不存在时会自动创建并启用。",
        "3. 价格必须是正数，最多两位小数，且不超过99999999.99元。",
        "4. 菜品类型可填 NORMAL 或 PACKAGE，留空默认为 NORMAL；套餐导入后默认下架。",
        "5. 分类名称需符合现有分类规则：最多8个汉字或16个英文字母宽度，最多两行，不能使用“买过”。",
        "6. 同一分类下菜品名称不能与已有菜品或本文件其他行重复。",
        "7. 任意一行存在错误时整份文件不会写入，请根据返回的行号修正后重新上传。",
        "8. 单个文件不超过5MB，一次最多导入1000行菜品。"
      };
      for (int index = 0; index < lines.length; index++) {
        instructions.createRow(index).createCell(0).setCellValue(lines[index]);
      }
      instructions.setColumnWidth(0, 100 * 256);

      workbook.write(output);
      return output.toByteArray();
    } catch (IOException exception) {
      throw new ResponseStatusException(
          HttpStatus.INTERNAL_SERVER_ERROR, "生成菜品导入模板失败", exception);
    }
  }

  private static CellStyle headerStyle(XSSFWorkbook workbook) {
    CellStyle style = workbook.createCellStyle();
    Font font = workbook.createFont();
    font.setBold(true);
    style.setFont(font);
    return style;
  }
}
