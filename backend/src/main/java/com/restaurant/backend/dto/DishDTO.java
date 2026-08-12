package com.restaurant.backend.dto;

import lombok.Data;

@Data
public class DishDTO {

    /** NORMAL 普通菜品；PACKAGE 套餐。旧请求不传时保持普通菜品。 */
    private String dishType;

    /**
     * 菜品名称。
     */
    private String name;

    /**
     * 菜品价格。
     */
    private Double price;

    /**
     * 菜品描述。
     */
    private String description;

    /**
     * 菜品详情页长描述。
     *
     * 第一版仅保存纯文本，支持换行。
     */
    private String detailDescription;

    /**
     * 菜品图片地址。
     *
     * 当前阶段只保存URL，
     * 暂时不做真正的图片上传。
     */
    private String imageUrl;

    /**
     * 所属分类ID。
     */
    private Long categoryId;

}
