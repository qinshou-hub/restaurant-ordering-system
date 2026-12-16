package com.restaurant.backend.dishimport;

import com.restaurant.backend.common.DishType;
import com.restaurant.backend.dto.CategoryDTO;
import com.restaurant.backend.dto.CategoryVO;
import com.restaurant.backend.dto.DishDTO;
import com.restaurant.backend.entity.Category;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.service.CategoryNameRules;
import com.restaurant.backend.service.CategoryService;
import com.restaurant.backend.service.DishService;
import com.restaurant.backend.repository.CategoryRepository;
import com.restaurant.backend.repository.DishRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** 先完整校验再在同一事务中写入，任何错误都不会留下部分分类或菜品。 */
@Service
public class DishImportService {

  private final DishImportWorkbookParser parser;
  private final CategoryRepository categoryRepository;
  private final DishRepository dishRepository;
  private final CategoryService categoryService;
  private final DishService dishService;

  public DishImportService(
      DishImportWorkbookParser parser,
      CategoryRepository categoryRepository,
      DishRepository dishRepository,
      CategoryService categoryService,
      DishService dishService) {
    this.parser = parser;
    this.categoryRepository = categoryRepository;
    this.dishRepository = dishRepository;
    this.categoryService = categoryService;
    this.dishService = dishService;
  }

  @Transactional
  public DishImportResultVO importDishes(MultipartFile file) {
    DishImportParseResult parsed = parser.parse(file);
    List<DishImportErrorVO> errors = new ArrayList<>(parsed.errors());

    Map<String, Long> categoryIds = new HashMap<>();
    for (Category category : categoryRepository.findAllByOrderBySortOrderAscIdAsc()) {
      categoryIds.put(categoryKey(category.getName()), category.getId());
    }
    Set<String> existingDishKeys = new HashSet<>();
    for (Dish dish : dishRepository.findAllWithCategoryByOrderByIdAsc()) {
      if (dish.getCategory() == null || dish.getName() == null) {
        continue;
      }
      existingDishKeys.add(
          DishImportWorkbookParser.duplicateKey(dish.getCategory().getName(), dish.getName()));
    }
    for (DishImportRow row : parsed.rows()) {
      String key = DishImportWorkbookParser.duplicateKey(row.categoryName(), row.dishName());
      if (existingDishKeys.contains(key)) {
        errors.add(
            new DishImportErrorVO(
                row.rowNumber(), DishImportTemplate.DISH, "该分类下已存在同名菜品"));
      }
    }
    if (!errors.isEmpty()) {
      errors.sort(Comparator.comparingInt(DishImportErrorVO::row));
      return new DishImportResultVO(false, parsed.totalRows(), 0, 0, List.copyOf(errors));
    }

    int createdCategories = 0;
    int createdDishes = 0;
    for (DishImportRow row : parsed.rows()) {
      String key = categoryKey(row.categoryName());
      Long categoryId = categoryIds.get(key);
      if (categoryId == null) {
        CategoryDTO categoryDTO = new CategoryDTO();
        categoryDTO.setName(row.categoryName());
        CategoryVO created = categoryService.addCategory(categoryDTO);
        categoryId = created.getId();
        categoryIds.put(key, categoryId);
        createdCategories++;
      }
      DishDTO dishDTO = new DishDTO();
      dishDTO.setName(row.dishName());
      dishDTO.setPrice(row.price());
      dishDTO.setDescription(row.description());
      dishDTO.setDetailDescription(row.detailDescription());
      dishDTO.setImageUrl(row.imageUrl());
      dishDTO.setCategoryId(categoryId);
      dishDTO.setDishType((row.dishType() == null ? DishType.NORMAL : row.dishType()).name());
      dishService.addDish(dishDTO);
      createdDishes++;
    }
    return new DishImportResultVO(
        true, parsed.totalRows(), createdCategories, createdDishes, List.of());
  }

  private static String categoryKey(String name) {
    return CategoryNameRules.comparable(name).trim().toLowerCase(Locale.ROOT);
  }
}
