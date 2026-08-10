package com.restaurant.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig
        implements WebMvcConfigurer {

    private final DishImageStorageProperties
            storageProperties;

    public WebMvcConfig(
            DishImageStorageProperties storageProperties
    ) {

        this.storageProperties =
                storageProperties;

    }

    @Override
    public void addResourceHandlers(
            ResourceHandlerRegistry registry
    ) {

        String publicPrefix =
                storageProperties
                        .getNormalizedPublicUrlPrefix();

        String location =
                storageProperties
                        .getNormalizedRootPath()
                        .toUri()
                        .toString();

        if (!location.endsWith("/")) {

            location = location + "/";

        }

        registry.addResourceHandler(
                        publicPrefix + "/**"
                )
                .addResourceLocations(location);

    }

}
