package com.restaurant.backend.dto;

import lombok.Data;

import java.util.List;

@Data
public class DishImageOrderDTO {

    /**
     * 按新的展示顺序提交当前菜品的全部图片ID。
     */
    private List<Long> imageIds;

}
