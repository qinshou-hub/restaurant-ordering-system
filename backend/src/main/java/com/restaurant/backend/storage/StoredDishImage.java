package com.restaurant.backend.storage;

public record StoredDishImage(
        String storageKey,
        String imageUrl,
        String contentType,
        long fileSize,
        String contentHash
) {
}
