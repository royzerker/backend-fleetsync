package com.fleetsync.service;

import org.springframework.web.multipart.MultipartFile;

public interface StorageService {
    String storeImage(String folder, MultipartFile file);

    void delete(String publicUrl);
}
