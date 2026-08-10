package com.restaurant.backend.storage;

import org.springframework.web.multipart.MultipartFile;

public interface DishImageStorage {

    StoredDishImage store(
            MultipartFile file,
            String extension,
            String contentType
    );

    void delete(
            String storageKey
    );

}
