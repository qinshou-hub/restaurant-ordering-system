package com.restaurant.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;

@Component
@ConfigurationProperties(
        prefix = "restaurant.storage.dish-image"
)
public class DishImageStorageProperties {

    private String rootDirectory =
            "./uploads/dishes";

    private String publicUrlPrefix =
            "/uploads/dishes";

    private long maxFileSize =
            5L * 1024L * 1024L;

    public String getRootDirectory() {

        return rootDirectory;

    }

    public void setRootDirectory(
            String rootDirectory
    ) {

        this.rootDirectory = rootDirectory;

    }

    public String getPublicUrlPrefix() {

        return publicUrlPrefix;

    }

    public void setPublicUrlPrefix(
            String publicUrlPrefix
    ) {

        this.publicUrlPrefix =
                publicUrlPrefix;

    }

    public long getMaxFileSize() {

        return maxFileSize;

    }

    public void setMaxFileSize(
            long maxFileSize
    ) {

        this.maxFileSize = maxFileSize;

    }

    public Path getNormalizedRootPath() {

        Path root = Path.of(rootDirectory)
                .toAbsolutePath()
                .normalize();

        if (root.getParent() == null) {

            throw new IllegalStateException(
                    "菜品图片目录不能是磁盘根目录"
            );

        }

        return root;

    }

    public String getNormalizedPublicUrlPrefix() {

        String prefix =
                publicUrlPrefix == null
                        ? ""
                        : publicUrlPrefix.trim();

        if (prefix.isEmpty()) {

            return "/uploads/dishes";

        }

        if (!prefix.startsWith("/")) {

            prefix = "/" + prefix;

        }

        while (
                prefix.length() > 1
                        &&
                        prefix.endsWith("/")
        ) {

            prefix = prefix.substring(
                    0,
                    prefix.length() - 1
            );

        }

        if (
                "/".equals(prefix)
                        ||
                        prefix.contains("..")
                        ||
                        prefix.contains("*")
        ) {

            throw new IllegalStateException(
                    "菜品图片公开路径配置不安全"
            );

        }

        return prefix;

    }

}
