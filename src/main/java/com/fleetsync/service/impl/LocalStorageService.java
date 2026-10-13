package com.fleetsync.service.impl;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.service.StorageService;

import lombok.extern.slf4j.Slf4j;

/**
 * Archivos en disco bajo {@code UPLOAD_DIR}, publicados en {@code /uploads/**}
 * (ver {@code WebConfig}). El nombre del archivo se genera (UUID); nunca se usa
 * el nombre original. El tipo se valida por sus primeros bytes, no por la extensión.
 */
@Slf4j
@Service
public class LocalStorageService implements StorageService {

    public static final String PUBLIC_PREFIX = "/uploads/";
    public static final String UNSUPPORTED_IMAGE = "UNSUPPORTED_IMAGE_TYPE";

    private final Path root;

    public LocalStorageService(FleetsyncProperties properties) {
        this.root = Path.of(properties.upload().dir()).toAbsolutePath().normalize();
    }

    public Path root() {
        return root;
    }

    @Override
    public String storeImage(String folder, MultipartFile file) {
        String extension = detectImageExtension(file);
        Path directory = root.resolve(folder).normalize();
        if (!directory.startsWith(root)) {
            throw new IllegalArgumentException("Carpeta fuera del directorio de subidas");
        }
        String fileName = UUID.randomUUID() + "." + extension;
        try (InputStream input = file.getInputStream()) {
            Files.createDirectories(directory);
            Files.copy(input, directory.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo guardar el archivo", ex);
        }
        return PUBLIC_PREFIX + root.relativize(directory.resolve(fileName)).toString().replace('\\', '/');
    }

    @Override
    public void delete(String publicUrl) {
        if (publicUrl == null || !publicUrl.startsWith(PUBLIC_PREFIX)) {
            return;
        }
        Path file = root.resolve(publicUrl.substring(PUBLIC_PREFIX.length())).normalize();
        if (!file.startsWith(root)) {
            return;
        }
        try {
            Files.deleteIfExists(file);
        } catch (IOException ex) {
            log.warn("No se pudo eliminar el archivo {}", file, ex);
        }
    }

    private static String detectImageExtension(MultipartFile file) {
        byte[] header = new byte[12];
        int read;
        try (InputStream input = file.getInputStream()) {
            read = input.readNBytes(header, 0, header.length);
        } catch (IOException ex) {
            throw new UncheckedIOException("No se pudo leer el archivo", ex);
        }
        if (read >= 3 && (header[0] & 0xFF) == 0xFF && (header[1] & 0xFF) == 0xD8 && (header[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (read >= 8 && Arrays.equals(Arrays.copyOf(header, 8),
                new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A })) {
            return "png";
        }
        if (read >= 12 && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return "webp";
        }
        throw new BusinessRuleException(UNSUPPORTED_IMAGE, "Solo se admiten imágenes JPG, PNG o WebP.");
    }
}
