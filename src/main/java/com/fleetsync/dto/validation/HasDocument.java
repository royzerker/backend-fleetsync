package com.fleetsync.dto.validation;

import com.fleetsync.entity.enums.DocumentType;

/** Request que contiene un documento de identidad validable con {@link ValidDocument}. */
public interface HasDocument {

    DocumentType documentType();

    String documentNumber();
}
