package com.restaurant.backend.storage;

import com.restaurant.backend.config.DishImageStorageProperties;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

@Component
public class LocalDishImageStorage
        implements DishImageStorage {

    private final DishImageStorageProperties
            storageProperties;

    public LocalDishImageStorage(
            DishImageStorageProperties storageProperties
    ) {

        this.storageProperties =
                storageProperties;

    }

    @Override
    public StoredDishImage store(
            MultipartFile file,
            String extension,
            String contentType
    ) {

        Path root = getRoot();
        String storageKey =
                UUID.randomUUID()
                        .toString()
                        .replace("-", "")
                        + "."
                        + extension;

        Path finalPath =
                resolveStorageKey(storageKey);
        Path temporaryPath = null;

        try {

            Files.createDirectories(root);

            Path temporaryRoot =
                    root.resolveSibling(
                            root.getFileName()
                                    + "-tmp"
                    );

            Files.createDirectories(
                    temporaryRoot
            );

            temporaryPath =
                    Files.createTempFile(
                            temporaryRoot,
                            ".upload-",
                            ".tmp"
                    );

            MessageDigest digest =
                    MessageDigest.getInstance(
                            "SHA-256"
                    );

            try (
                    InputStream input =
                            new DigestInputStream(
                                    file.getInputStream(),
                                    digest
                            )
            ) {

                Files.copy(
                        input,
                        temporaryPath,
                        StandardCopyOption.REPLACE_EXISTING
                );

            }

            moveToFinalPath(
                    temporaryPath,
                    finalPath
            );

            temporaryPath = null;

            String imageUrl =
                    storageProperties
                            .getNormalizedPublicUrlPrefix()
                            + "/"
                            + storageKey;

            return new StoredDishImage(
                    storageKey,
                    imageUrl,
                    contentType,
                    Files.size(finalPath),
                    HexFormat.of()
                            .formatHex(
                                    digest.digest()
                            )
            );

        } catch (
                IOException
                        |
                        NoSuchAlgorithmException error
        ) {

            deleteQuietly(temporaryPath);
            deleteQuietly(finalPath);

            throw new DishImageStorageException(
                    "菜品图片保存失败",
                    error
            );

        }

    }

    @Override
    public void delete(
            String storageKey
    ) {

        if (
                storageKey == null
                        ||
                        storageKey.isBlank()
        ) {

            return;

        }

        Path target =
                resolveStorageKey(storageKey);

        try {

            Files.deleteIfExists(target);

        } catch (IOException error) {

            throw new DishImageStorageException(
                    "菜品图片删除失败",
                    error
            );

        }

    }

    private Path getRoot() {

        return storageProperties
                .getNormalizedRootPath();

    }

    private Path resolveStorageKey(
            String storageKey
    ) {

        if (
                storageKey.contains("/")
                        ||
                        storageKey.contains("\\")
                        ||
                        storageKey.contains("..")
        ) {

            throw new DishImageStorageException(
                    "非法的图片存储键",
                    null
            );

        }

        Path root = getRoot();
        Path target =
                root.resolve(storageKey)
                        .normalize();

        if (!target.startsWith(root)) {

            throw new DishImageStorageException(
                    "非法的图片存储路径",
                    null
            );

        }

        return target;

    }

    private void moveToFinalPath(
            Path source,
            Path target
    ) throws IOException {

        try {

            Files.move(
                    source,
                    target,
                    StandardCopyOption.ATOMIC_MOVE
            );

        } catch (
                AtomicMoveNotSupportedException error
        ) {

            Files.move(
                    source,
                    target
            );

        }

    }

    private void deleteQuietly(
            Path path
    ) {

        if (path == null) {

            return;

        }

        try {

            Files.deleteIfExists(path);

        } catch (IOException ignored) {

            // 上传失败后的尽力补偿，不覆盖原始异常。

        }

    }

}
