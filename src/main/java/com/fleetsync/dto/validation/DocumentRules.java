package com.fleetsync.dto.validation;

import java.util.regex.Pattern;

import com.fleetsync.entity.enums.DocumentType;

/** Formato de documentos de identidad (PRD-02 RN-02-01). */
public final class DocumentRules {

    private static final Pattern DNI = Pattern.compile("^\\d{8}$");
    private static final Pattern RUC = Pattern.compile("^(10|20)\\d{9}$");
    private static final Pattern CE = Pattern.compile("^[A-Za-z0-9]{9,12}$");
    private static final Pattern PASAPORTE = Pattern.compile("^[A-Za-z0-9]{6,12}$");

    private DocumentRules() {
    }

    public static boolean isValid(DocumentType type, String number) {
        if (type == null || number == null) {
            return true; // @NotNull / @NotBlank se encargan de los nulos
        }
        Pattern pattern = switch (type) {
            case DNI -> DNI;
            case RUC -> RUC;
            case CE -> CE;
            case PASAPORTE -> PASAPORTE;
        };
        return pattern.matcher(number.trim()).matches();
    }

    public static String formatDescription(DocumentType type) {
        return switch (type) {
            case DNI -> "El DNI debe tener 8 dígitos";
            case RUC -> "El RUC debe tener 11 dígitos y empezar con 10 o 20";
            case CE -> "El carné de extranjería debe tener de 9 a 12 caracteres alfanuméricos";
            case PASAPORTE -> "El pasaporte debe tener de 6 a 12 caracteres alfanuméricos";
        };
    }
}
