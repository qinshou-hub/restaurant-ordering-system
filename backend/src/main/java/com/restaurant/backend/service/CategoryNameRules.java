package com.restaurant.backend.service;

import com.restaurant.backend.exception.BusinessException;

/** 分类名称在手动维护和批量导入之间共用同一套格式与重复比较规则。 */
public final class CategoryNameRules {

  private CategoryNameRules() {}

  public static String normalize(String name) {
    if (name == null || name.isBlank()) {
      throw new BusinessException("分类名称不能为空");
    }
    String normalizedName = name.replace("\r\n", "\n").replace('\r', '\n').trim();
    String[] lines = normalizedName.split("\n", -1);
    if (lines.length > 2) {
      throw new BusinessException("分类名称最多只能显示两行");
    }
    for (int index = 0; index < lines.length; index++) {
      lines[index] = lines[index].trim();
      if (lines[index].isEmpty()) {
        throw new BusinessException("分类名称换行前后不能为空");
      }
    }
    normalizedName = String.join("\n", lines);
    if ("买过".equals(comparable(normalizedName))) {
      throw new BusinessException("买过是系统专属分类，不能手动设置");
    }
    if (calculateDisplayWidth(normalizedName) > 16) {
      throw new BusinessException("分类名称不能超过8个汉字或16个英文字母的宽度");
    }
    if (lines.length == 2
        && (calculateDisplayWidth(lines[0]) > 8 || calculateDisplayWidth(lines[1]) > 8)) {
      throw new BusinessException("手动换行时每行不能超过4个汉字或8个英文字母的宽度");
    }
    return normalizedName;
  }

  /** 换行只是展示设置，不应让同一个名称绕过重复校验。 */
  public static String comparable(String value) {
    return value == null ? "" : value.replace("\r", "").replace("\n", "");
  }

  /** 计算分类名称的显示宽度。 ASCII半角字符计1，中文、全角字符和Emoji等计2。 */
  private static int calculateDisplayWidth(String value) {
    int width = 0;
    for (int offset = 0; offset < value.length(); ) {
      int codePoint = value.codePointAt(offset);
      if (codePoint != '\n' && codePoint != '\r') {
        width += codePoint <= 0x7f ? 1 : 2;
      }
      offset += Character.charCount(codePoint);
    }
    return width;
  }
}
