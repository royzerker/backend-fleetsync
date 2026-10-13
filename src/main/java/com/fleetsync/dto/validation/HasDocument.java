package com.fleetsync.dto.validation;

import com.fleetsync.entity.enums.DocumentType;

public interface HasDocument {
    DocumentType documentType();

    String documentNumber();
}
