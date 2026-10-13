package com.fleetsync.service.report;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * CSV para Excel en español (PRD-10 HU-10-07): UTF-8 con BOM, separador {@code ;},
 * fechas dd/MM/yyyy y montos con punto decimal sin separador de miles.
 */
public final class CsvWriter {

    private static final char SEPARATOR = ';';
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final List<String> lines = new ArrayList<>();

    public CsvWriter row(Object... values) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(SEPARATOR);
            }
            line.append(escape(format(values[i])));
        }
        lines.add(line.toString());
        return this;
    }

    public CsvWriter blank() {
        lines.add("");
        return this;
    }

    public byte[] toBytes() {
        return ("﻿" + String.join("\r\n", lines) + "\r\n").getBytes(StandardCharsets.UTF_8);
    }

    private static String format(Object value) {
        if (value == null) {
            return "";
        }
        if (value instanceof BigDecimal decimal) {
            return decimal.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString();
        }
        if (value instanceof LocalDate date) {
            return date.format(DATE);
        }
        return value.toString();
    }

    /** Comillas si el valor tiene separador, comillas o saltos; evita fórmulas inyectadas en Excel. */
    static String escape(String value) {
        String safe = !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0 && !isNumber(value) ? "'" + value : value;
        if (safe.indexOf(SEPARATOR) >= 0 || safe.indexOf('"') >= 0 || safe.indexOf('\n') >= 0 || safe.indexOf('\r') >= 0) {
            return '"' + safe.replace("\"", "\"\"") + '"';
        }
        return safe;
    }

    private static boolean isNumber(String value) {
        return value.matches("-?\\d+(\\.\\d+)?");
    }
}
