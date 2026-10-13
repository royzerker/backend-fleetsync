package com.fleetsync.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * Almacenamiento de archivos subidos (PRD-03 HU-03-04). La implementación actual
 * guarda en disco local ({@code UPLOAD_DIR}); se puede reemplazar por un
 * almacenamiento de objetos sin cambiar los services.
 */
public interface StorageService {

    /**
     * Guarda una imagen (JPG, PNG o WebP, validada por su contenido real) en la
     * carpeta indicada y devuelve la URL pública relativa (ej. {@code /uploads/vehicles/...}).
     *
     * @throws com.fleetsync.exception.BusinessRuleException si el archivo no es una imagen admitida
     */
    String storeImage(String folder, MultipartFile file);

    /** Elimina el archivo de una URL devuelta por {@link #storeImage}. Ignora URLs ajenas. */
    void delete(String publicUrl);
}
