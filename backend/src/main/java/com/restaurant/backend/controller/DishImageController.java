package com.restaurant.backend.controller;

import com.restaurant.backend.common.Result;
import com.restaurant.backend.dto.DishImageOrderDTO;
import com.restaurant.backend.dto.DishImageVO;
import com.restaurant.backend.service.DishImageService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/dishes/{dishId}/images")
public class DishImageController {

    private final DishImageService
            dishImageService;

    public DishImageController(
            DishImageService dishImageService
    ) {

        this.dishImageService =
                dishImageService;

    }

    /**
     * 商家查询指定菜品的全部图片。
     */
    @GetMapping
    public Result<List<DishImageVO>> getImages(
            @PathVariable Long dishId
    ) {

        return Result.success(
                dishImageService
                        .getImages(dishId)
        );

    }

    /**
     * 商家上传一张菜品图片。
     */
    @PostMapping(
            consumes =
                    MediaType.MULTIPART_FORM_DATA_VALUE
    )
    public Result<DishImageVO> upload(
            @PathVariable Long dishId,
            @RequestParam("file")
            MultipartFile file
    ) {

        return Result.success(
                dishImageService
                        .uploadImage(
                                dishId,
                                file
                        )
        );

    }

    /**
     * 商家删除一张菜品图片。
     */
    @DeleteMapping("/{imageId}")
    public Result<List<DishImageVO>> delete(
            @PathVariable Long dishId,
            @PathVariable Long imageId
    ) {

        return Result.success(
                dishImageService
                        .deleteImage(
                                dishId,
                                imageId
                        )
        );

    }

    /**
     * 商家调整指定菜品的图片顺序。
     */
    @PutMapping("/order")
    public Result<List<DishImageVO>> reorder(
            @PathVariable Long dishId,
            @RequestBody
            DishImageOrderDTO dto
    ) {

        return Result.success(
                dishImageService
                        .reorderImages(
                                dishId,
                                dto
                        )
        );

    }

}
