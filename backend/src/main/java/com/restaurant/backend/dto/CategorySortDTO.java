package com.restaurant.backend.dto;

import java.util.List;
import lombok.Data;

@Data
public class CategorySortDTO {

  /** 全部分类ID，数组顺序即新的展示顺序。 */
  private List<Long> categoryIds;
}
