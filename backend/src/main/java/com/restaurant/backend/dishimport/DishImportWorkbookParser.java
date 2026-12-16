package com.restaurant.backend.dishimport;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.service.CategoryNameRules;
import com.restaurant.backend.util.Money;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/** 读取并校验导入工作簿；行级错误全部收集，格式级错误抛出 BusinessException。 */
@Component
public class DishImportWorkbookParser {

  public DishImportParseResult parse(MultipartFile file) {
    if (file == null || file.isEmpty()) {
      throw new BusinessException("请选择要导入的Excel文件");
    }
    String filename = file.getOriginalFilename();
    if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
      throw new BusinessException("仅支持.xlsx格式的Excel文件");
    }
    if (file.getSize() > DishImportTemplate.MAX_FILE_BYTES) {
      throw new BusinessException("导入文件不能超过5MB");
    }
    try {
      return parse(file.getBytes());
    } catch (IOException exception) {
      throw new BusinessException("读取导入文件失败，请重试");
    }
  }

  public DishImportParseResult parse(byte[] bytes) {
    if (bytes == null || bytes.length == 0) {
      throw new BusinessException("请选择要导入的Excel文件");
    }
    if (bytes.length > DishImportTemplate.MAX_FILE_BYTES) {
      throw new BusinessException("导入文件不能超过5MB");
    }
    try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
      Sheet sheet = workbook.getSheet(DishImportTemplate.SHEET_NAME);
      if (sheet == null) {
        throw new BusinessException("导入文件缺少“" + DishImportTemplate.SHEET_NAME + "”工作表");
      }
      return parseSheet(sheet);
    } catch (BusinessException exception) {
      throw exception;
    } catch (Exception exception) {
      throw new BusinessException("Excel文件格式不正确或已损坏");
    }
  }

  private DishImportParseResult parseSheet(Sheet sheet) {
    Row header = sheet.getRow(0);
    if (header == null) {
      throw new BusinessException("导入文件缺少表头");
    }
    Map<String, Integer> columns = parseHeader(header);
    for (String required : DishImportTemplate.REQUIRED_COLUMNS) {
      if (!columns.containsKey(required)) {
        throw new BusinessException("缺少必填列：" + required);
      }
    }

    List<DishImportRow> rows = new ArrayList<>();
    List<DishImportErrorVO> errors = new ArrayList<>();
    Map<String, Integer> firstRowByKey = new HashMap<>();
    int totalRows = 0;
    int lastRowNumber = sheet.getLastRowNum();
    for (int rowIndex = 1; rowIndex <= lastRowNumber; rowIndex++) {
      Row row = sheet.getRow(rowIndex);
      if (row == null || isBlankRow(row, columns.values())) {
        continue;
      }
      totalRows++;
      if (totalRows > DishImportTemplate.MAX_DATA_ROWS) {
        throw new BusinessException(
            "一次最多导入" + DishImportTemplate.MAX_DATA_ROWS + "行菜品");
      }
      int rowNumber = rowIndex + 1;
      List<DishImportErrorVO> rowErrors = new ArrayList<>();
      String categoryRaw =
          readCell(row, columns.get(DishImportTemplate.CATEGORY), DishImportTemplate.CATEGORY, rowNumber, rowErrors);
      String dishRaw =
          readCell(row, columns.get(DishImportTemplate.DISH), DishImportTemplate.DISH, rowNumber, rowErrors);
      String priceRaw =
          readCell(row, columns.get(DishImportTemplate.PRICE), DishImportTemplate.PRICE, rowNumber, rowErrors);
      String descriptionRaw =
          readCell(row, columns.get(DishImportTemplate.DESCRIPTION), DishImportTemplate.DESCRIPTION, rowNumber, rowErrors);
      String detailRaw =
          readCell(row, columns.get(DishImportTemplate.DETAIL_DESCRIPTION), DishImportTemplate.DETAIL_DESCRIPTION, rowNumber, rowErrors);
      String imageRaw =
          readCell(row, columns.get(DishImportTemplate.IMAGE_URL), DishImportTemplate.IMAGE_URL, rowNumber, rowErrors);
      String dishTypeRaw =
          readCell(row, columns.get(DishImportTemplate.DISH_TYPE), DishImportTemplate.DISH_TYPE, rowNumber, rowErrors);

      String categoryName = normalizeCategory(categoryRaw, rowNumber, rowErrors);
      String dishName = normalizeDishName(dishRaw, rowNumber, rowErrors);
      Double price = parsePrice(priceRaw, rowNumber, rowErrors);
      String description = normalizeOptional(descriptionRaw, 500, "菜品描述不能超过500个字符", DishImportTemplate.DESCRIPTION, rowNumber, rowErrors);
      String detailDescription = normalizeOptional(detailRaw, 10000, "菜品详细描述不能超过10000个字符", DishImportTemplate.DETAIL_DESCRIPTION, rowNumber, rowErrors);
      String imageUrl = normalizeOptional(imageRaw, 1000, "图片地址不能超过1000个字符", DishImportTemplate.IMAGE_URL, rowNumber, rowErrors);
      DishType dishType = parseDishType(dishTypeRaw, rowNumber, rowErrors);

      if (categoryName != null && dishName != null) {
        String key = duplicateKey(categoryName, dishName);
        Integer firstRow = firstRowByKey.putIfAbsent(key, rowNumber);
        if (firstRow != null) {
          rowErrors.add(
              new DishImportErrorVO(
                  rowNumber,
                  DishImportTemplate.DISH,
                  "与第" + firstRow + "行菜品重复（分类+菜品名称）"));
        }
      }
      if (rowErrors.isEmpty()) {
        rows.add(
            new DishImportRow(
                rowNumber,
                categoryName,
                dishName,
                price,
                description,
                detailDescription,
                imageUrl,
                dishType));
      } else {
        errors.addAll(rowErrors);
      }
    }
    if (totalRows == 0) {
      throw new BusinessException("导入文件中没有菜品数据");
    }
    return new DishImportParseResult(rows, errors, totalRows);
  }

  /** 分类与菜品名称都按“去掉展示换行、忽略大小写和首尾空格”比较。 */
  public static String duplicateKey(String categoryName, String dishName) {
    return CategoryNameRules.comparable(categoryName).trim().toLowerCase(Locale.ROOT)
        + "\u0000"
        + dishName.trim().toLowerCase(Locale.ROOT);
  }

  private Map<String, Integer> parseHeader(Row header) {
    Map<String, Integer> columns = new LinkedHashMap<>();
    Set<String> allowed = new HashSet<>(DishImportTemplate.COLUMNS);
    for (int index = 0; index < header.getLastCellNum(); index++) {
      Cell cell = header.getCell(index);
      String name = readHeaderCell(cell);
      if (name.isEmpty()) {
        continue;
      }
      if (!allowed.contains(name)) {
        throw new BusinessException("表头包含未知列：" + name);
      }
      if (columns.putIfAbsent(name, index) != null) {
        throw new BusinessException("表头包含重复列：" + name);
      }
    }
    return columns;
  }

  private String readHeaderCell(Cell cell) {
    if (cell == null) {
      return "";
    }
    CellType type = cell.getCellType();
    if (type == CellType.FORMULA || type == CellType.ERROR) {
      throw new BusinessException("表头格式不正确");
    }
    if (type == CellType.STRING) {
      return cell.getStringCellValue().trim();
    }
    if (type == CellType.NUMERIC) {
      return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
    }
    if (type == CellType.BOOLEAN) {
      return String.valueOf(cell.getBooleanCellValue());
    }
    return "";
  }

  private boolean isBlankRow(Row row, Iterable<Integer> columnIndexes) {
    for (Integer index : columnIndexes) {
      if (index == null) {
        continue;
      }
      Cell cell = row.getCell(index);
      if (cell == null || cell.getCellType() == CellType.BLANK) {
        continue;
      }
      if (cell.getCellType() == CellType.STRING && cell.getStringCellValue().isBlank()) {
        continue;
      }
      return false;
    }
    return true;
  }

  private String readCell(
      Row row, Integer columnIndex, String column, int rowNumber, List<DishImportErrorVO> errors) {
    if (columnIndex == null) {
      return "";
    }
    Cell cell = row.getCell(columnIndex);
    if (cell == null) {
      return "";
    }
    CellType type = cell.getCellType();
    if (type == CellType.FORMULA) {
      errors.add(new DishImportErrorVO(rowNumber, column, "不支持公式，请填写普通文本或数值"));
      return null;
    }
    if (type == CellType.ERROR) {
      errors.add(new DishImportErrorVO(rowNumber, column, "单元格内容无法读取"));
      return null;
    }
    if (type == CellType.STRING) {
      return cell.getStringCellValue().trim();
    }
    if (type == CellType.NUMERIC) {
      return BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
    }
    if (type == CellType.BOOLEAN) {
      return String.valueOf(cell.getBooleanCellValue());
    }
    return "";
  }

  private String normalizeCategory(String raw, int rowNumber, List<DishImportErrorVO> errors) {
    if (raw == null) {
      return null;
    }
    if (raw.isBlank()) {
      errors.add(
          new DishImportErrorVO(rowNumber, DishImportTemplate.CATEGORY, "分类名称不能为空"));
      return null;
    }
    try {
      return CategoryNameRules.normalize(raw);
    } catch (BusinessException exception) {
      errors.add(new DishImportErrorVO(rowNumber, DishImportTemplate.CATEGORY, exception.getMessage()));
      return null;
    }
  }

  private String normalizeDishName(String raw, int rowNumber, List<DishImportErrorVO> errors) {
    if (raw == null) {
      return null;
    }
    String name = raw.trim();
    if (name.isEmpty()) {
      errors.add(new DishImportErrorVO(rowNumber, DishImportTemplate.DISH, "菜品名称不能为空"));
      return null;
    }
    if (name.length() > 100) {
      errors.add(
          new DishImportErrorVO(rowNumber, DishImportTemplate.DISH, "菜品名称不能超过100个字符"));
      return null;
    }
    return name;
  }

  private Double parsePrice(String raw, int rowNumber, List<DishImportErrorVO> errors) {
    if (raw == null) {
      return null;
    }
    String text = raw.trim();
    if (text.isEmpty()) {
      errors.add(new DishImportErrorVO(rowNumber, DishImportTemplate.PRICE, "菜品价格不能为空"));
      return null;
    }
    try {
      BigDecimal parsed = new BigDecimal(text);
      double value = parsed.doubleValue();
      if (!Double.isFinite(value)) {
        throw new NumberFormatException();
      }
      Money.positivePrice(value);
      return value;
    } catch (NumberFormatException exception) {
      errors.add(new DishImportErrorVO(rowNumber, DishImportTemplate.PRICE, "菜品价格必须是有效数字"));
      return null;
    } catch (BusinessException exception) {
      errors.add(new DishImportErrorVO(rowNumber, DishImportTemplate.PRICE, exception.getMessage()));
      return null;
    }
  }

  private String normalizeOptional(
      String raw,
      int maxLength,
      String message,
      String column,
      int rowNumber,
      List<DishImportErrorVO> errors) {
    if (raw == null) {
      return null;
    }
    String text = raw.trim();
    if (text.isEmpty()) {
      return null;
    }
    if (text.length() > maxLength) {
      errors.add(new DishImportErrorVO(rowNumber, column, message));
      return null;
    }
    return text;
  }

  private DishType parseDishType(
      String raw, int rowNumber, List<DishImportErrorVO> errors) {
    if (raw == null) {
      return null;
    }
    if (raw.isBlank()) {
      return DishType.NORMAL;
    }
    try {
      return DishType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
    } catch (IllegalArgumentException exception) {
      errors.add(
          new DishImportErrorVO(
              rowNumber, DishImportTemplate.DISH_TYPE, "菜品类型只能是NORMAL或PACKAGE"));
      return null;
    }
  }
}
