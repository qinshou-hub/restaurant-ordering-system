package com.restaurant.backend.service;

import com.restaurant.backend.config.DishImageStorageProperties;
import com.restaurant.backend.dto.DishImageOrderDTO;
import com.restaurant.backend.dto.DishImageVO;
import com.restaurant.backend.entity.Dish;
import com.restaurant.backend.entity.DishImage;
import com.restaurant.backend.exception.BusinessException;
import com.restaurant.backend.repository.DishImageRepository;
import com.restaurant.backend.repository.DishRepository;
import com.restaurant.backend.storage.DishImageStorage;
import com.restaurant.backend.storage.DishImageStorageException;
import com.restaurant.backend.storage.StoredDishImage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DishImageService {

    private static final Logger LOGGER =
            LoggerFactory.getLogger(
                    DishImageService.class
            );

    private static final int MAX_IMAGE_COUNT = 6;

    private static final int TEMPORARY_SORT_OFFSET = 1000;

    private final DishRepository dishRepository;

    private final DishImageRepository
            dishImageRepository;

    private final DishImageStorage dishImageStorage;

    private final DishImageStorageProperties
            storageProperties;

    public DishImageService(
            DishRepository dishRepository,
            DishImageRepository dishImageRepository,
            DishImageStorage dishImageStorage,
            DishImageStorageProperties storageProperties
    ) {

        this.dishRepository = dishRepository;
        this.dishImageRepository =
                dishImageRepository;
        this.dishImageStorage =
                dishImageStorage;
        this.storageProperties =
                storageProperties;

    }

    /**
     * 商家读取指定菜品的图片。
     */
    @Transactional(readOnly = true)
    public List<DishImageVO> getImages(
            Long dishId
    ) {

        validateDishId(dishId);

        if (!dishRepository.existsById(dishId)) {

            throw new BusinessException(
                    "菜品不存在"
            );

        }

        return convertImages(
                dishImageRepository
                        .findByDish_IdOrderBySortOrderAscIdAsc(
                                dishId
                        )
        );

    }

    /**
     * 商家上传一张菜品图片。
     */
    @Transactional
    public DishImageVO uploadImage(
            Long dishId,
            MultipartFile file
    ) {

        validateDishId(dishId);
        ImageType imageType =
                validateImageFile(file);

        Dish dish = getDishForUpdate(dishId);
        List<DishImage> currentImages =
                getImageEntities(dishId);

        if (currentImages.size() >= MAX_IMAGE_COUNT) {

            throw new BusinessException(
                    "每个菜品最多上传6张图片"
            );

        }

        StoredDishImage stored =
                dishImageStorage.store(
                        file,
                        imageType.extension(),
                        imageType.contentType()
                );

        /*
         * 从文件落盘成功起就注册回滚补偿，
         * 后续任何数据库异常都不会遗留该文件。
         */
        registerRollbackFileCleanup(
                stored.storageKey()
        );

        if (
                dishImageRepository
                        .existsByDish_IdAndContentHash(
                                dishId,
                                stored.contentHash()
                        )
        ) {

            throw new BusinessException(
                    "该图片已经上传过"
            );

        }

        int nextSortOrder =
                currentImages.isEmpty()
                        ? 0
                        : currentImages
                                .get(currentImages.size() - 1)
                                .getSortOrder()
                                + 1;

        DishImage image = new DishImage();
        image.setDish(dish);
        image.setImageUrl(stored.imageUrl());
        image.setStorageKey(stored.storageKey());
        image.setContentType(stored.contentType());
        image.setFileSize(stored.fileSize());
        image.setContentHash(stored.contentHash());
        image.setSortOrder(nextSortOrder);

        DishImage saved =
                dishImageRepository
                        .saveAndFlush(image);

        if (currentImages.isEmpty()) {

            dish.setImageUrl(
                    saved.getImageUrl()
            );

            dishRepository.save(dish);

        }

        return convertImage(
                saved,
                currentImages.isEmpty()
        );

    }

    /**
     * 商家删除一张菜品图片。
     */
    @Transactional
    public List<DishImageVO> deleteImage(
            Long dishId,
            Long imageId
    ) {

        validateDishId(dishId);

        if (imageId == null) {

            throw new BusinessException(
                    "图片ID不能为空"
            );

        }

        Dish dish = getDishForUpdate(dishId);
        DishImage image =
                dishImageRepository
                        .findByIdAndDish_Id(
                                imageId,
                                dishId
                        )
                        .orElseThrow(
                                () ->
                                        new BusinessException(
                                                "图片不存在或不属于该菜品"
                                        )
                        );

        String storageKey =
                image.getStorageKey();

        dishImageRepository.delete(image);
        dishImageRepository.flush();

        List<DishImage> remaining =
                getImageEntities(dishId);

        normalizeSortOrders(remaining);
        syncCover(dish, remaining);

        registerAfterCommitFileDelete(
                storageKey
        );

        return convertImages(remaining);

    }

    /**
     * 商家按照提交的完整ID列表调整图片顺序。
     */
    @Transactional
    public List<DishImageVO> reorderImages(
            Long dishId,
            DishImageOrderDTO dto
    ) {

        validateDishId(dishId);
        Dish dish = getDishForUpdate(dishId);
        List<DishImage> current =
                getImageEntities(dishId);

        List<Long> imageIds =
                dto == null
                        ? null
                        : dto.getImageIds();

        validateOrderRequest(
                current,
                imageIds
        );

        if (current.isEmpty()) {

            return List.of();

        }

        Map<Long, DishImage> byId =
                new HashMap<>();

        for (DishImage image : current) {

            byId.put(
                    image.getId(),
                    image
            );

        }

        List<DishImage> reordered =
                new ArrayList<>();

        for (Long imageId : imageIds) {

            reordered.add(
                    byId.get(imageId)
            );

        }

        normalizeSortOrders(reordered);
        syncCover(dish, reordered);

        return convertImages(reordered);

    }

    private Dish getDishForUpdate(
            Long dishId
    ) {

        return dishRepository
                .findByIdForImageUpdate(dishId)
                .orElseThrow(
                        () ->
                                new BusinessException(
                                        "菜品不存在"
                                )
                );

    }

    private List<DishImage> getImageEntities(
            Long dishId
    ) {

        return dishImageRepository
                .findByDish_IdOrderBySortOrderAscIdAsc(
                        dishId
                );

    }

    private void normalizeSortOrders(
            List<DishImage> images
    ) {

        for (int index = 0;
             index < images.size();
             index++) {

            images.get(index)
                    .setSortOrder(
                            TEMPORARY_SORT_OFFSET
                                    + index
                    );

        }

        dishImageRepository
                .saveAllAndFlush(images);

        for (int index = 0;
             index < images.size();
             index++) {

            images.get(index)
                    .setSortOrder(index);

        }

        dishImageRepository
                .saveAllAndFlush(images);

    }

    private void syncCover(
            Dish dish,
            List<DishImage> images
    ) {

        dish.setImageUrl(
                images.isEmpty()
                        ? null
                        : images.get(0)
                                .getImageUrl()
        );

        dishRepository.save(dish);

    }

    private void validateOrderRequest(
            List<DishImage> current,
            List<Long> requestedIds
    ) {

        if (requestedIds == null) {

            throw new BusinessException(
                    "图片顺序不能为空"
            );

        }

        if (requestedIds.size() != current.size()) {

            throw new BusinessException(
                    "必须提交该菜品当前全部图片ID"
            );

        }

        if (
                requestedIds.stream()
                        .anyMatch(id -> id == null)
        ) {

            throw new BusinessException(
                    "图片ID不能为空"
            );

        }

        Set<Long> requestedSet =
                new HashSet<>(requestedIds);

        if (requestedSet.size() != requestedIds.size()) {

            throw new BusinessException(
                    "图片ID不能重复"
            );

        }

        Set<Long> currentSet =
                new HashSet<>();

        for (DishImage image : current) {

            currentSet.add(image.getId());

        }

        if (!currentSet.equals(requestedSet)) {

            throw new BusinessException(
                    "图片顺序包含无效ID"
            );

        }

    }

    private ImageType validateImageFile(
            MultipartFile file
    ) {

        if (
                file == null
                        ||
                        file.isEmpty()
        ) {

            throw new BusinessException(
                    "请选择要上传的图片"
            );

        }

        if (
                file.getSize()
                        > storageProperties.getMaxFileSize()
        ) {

            throw new BusinessException(
                    "图片大小不能超过5MB"
            );

        }

        byte[] header;

        try (
                InputStream input =
                        file.getInputStream()
        ) {

            header = input.readNBytes(12);

        } catch (IOException error) {

            throw new BusinessException(
                    "无法读取上传的图片"
            );

        }

        if (isJpeg(header)) {

            return new ImageType(
                    "jpg",
                    "image/jpeg"
            );

        }

        if (isPng(header)) {

            return new ImageType(
                    "png",
                    "image/png"
            );

        }

        if (isWebp(header)) {

            return new ImageType(
                    "webp",
                    "image/webp"
            );

        }

        throw new BusinessException(
                "仅支持JPEG、PNG或WebP图片"
        );

    }

    private boolean isJpeg(
            byte[] header
    ) {

        return header.length >= 3
                &&
                (header[0] & 0xFF) == 0xFF
                &&
                (header[1] & 0xFF) == 0xD8
                &&
                (header[2] & 0xFF) == 0xFF;

    }

    private boolean isPng(
            byte[] header
    ) {

        int[] signature = {
                0x89,
                0x50,
                0x4E,
                0x47,
                0x0D,
                0x0A,
                0x1A,
                0x0A
        };

        if (header.length < signature.length) {

            return false;

        }

        for (int index = 0;
             index < signature.length;
             index++) {

            if (
                    (header[index] & 0xFF)
                            != signature[index]
            ) {

                return false;

            }

        }

        return true;

    }

    private boolean isWebp(
            byte[] header
    ) {

        return header.length >= 12
                &&
                header[0] == 'R'
                &&
                header[1] == 'I'
                &&
                header[2] == 'F'
                &&
                header[3] == 'F'
                &&
                header[8] == 'W'
                &&
                header[9] == 'E'
                &&
                header[10] == 'B'
                &&
                header[11] == 'P';

    }

    private void validateDishId(
            Long dishId
    ) {

        if (dishId == null) {

            throw new BusinessException(
                    "菜品ID不能为空"
            );

        }

    }

    private List<DishImageVO> convertImages(
            List<DishImage> images
    ) {

        List<DishImageVO> result =
                new ArrayList<>();

        for (int index = 0;
             index < images.size();
             index++) {

            result.add(
                    convertImage(
                            images.get(index),
                            index == 0
                    )
            );

        }

        return result;

    }

    private DishImageVO convertImage(
            DishImage image,
            boolean cover
    ) {

        DishImageVO vo =
                new DishImageVO();

        vo.setId(image.getId());
        vo.setImageUrl(image.getImageUrl());
        vo.setSortOrder(image.getSortOrder());
        vo.setCover(cover);

        return vo;

    }

    private void registerRollbackFileCleanup(
            String storageKey
    ) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCompletion(
                                    int status
                            ) {

                                if (
                                        status
                                                == STATUS_ROLLED_BACK
                                ) {

                                    deleteStoredFileQuietly(
                                            storageKey,
                                            "数据库回滚补偿"
                                    );

                                }

                            }
                        }
                );

    }

    private void registerAfterCommitFileDelete(
            String storageKey
    ) {

        TransactionSynchronizationManager
                .registerSynchronization(
                        new TransactionSynchronization() {

                            @Override
                            public void afterCommit() {

                                deleteStoredFileQuietly(
                                        storageKey,
                                        "数据库提交后删除"
                                );

                            }
                        }
                );

    }

    private void deleteStoredFileQuietly(
            String storageKey,
            String operation
    ) {

        try {

            dishImageStorage.delete(storageKey);

        } catch (
                DishImageStorageException error
        ) {

            LOGGER.error(
                    "{}菜品图片文件失败，storageKey={}",
                    operation,
                    storageKey,
                    error
            );

        }

    }

    private record ImageType(
            String extension,
            String contentType
    ) {
    }

}
