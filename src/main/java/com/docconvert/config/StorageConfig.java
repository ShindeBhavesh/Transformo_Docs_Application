package com.docconvert.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Configuration
@Slf4j
public class StorageConfig {

    @Value("${app.upload.dir:./uploads}")
    private String uploadDir;

    @Value("${app.converted.dir:./converted}")
    private String convertedDir;

    @Value("${app.temp.dir:./temp}")
    private String tempDir;

    @Value("${app.thumbnails.dir:./thumbnails}")
    private String thumbnailsDir;

    @PostConstruct
    public void init() {
        createDirectory(uploadDir);
        createDirectory(convertedDir);
        createDirectory(tempDir);
        createDirectory(thumbnailsDir);
        createDirectory("./logs");
        createDirectory("./tessdata");
    }

    private void createDirectory(String dir) {
        try {
            Path path = Paths.get(dir).toAbsolutePath().normalize();
            if (!Files.exists(path)) {
                Files.createDirectories(path);
                log.info("Created directory: {}", path);
            }
        } catch (IOException e) {
            log.error("Could not create directory: {}", dir, e);
            throw new RuntimeException("Could not create directory: " + dir, e);
        }
    }
}