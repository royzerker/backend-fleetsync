package com.fleetsync.entity.enums;

import java.math.BigDecimal;

/**
 * Operador con el que se evalúa un SLA: {@code medido <operador> umbral}
 * (PRD-07 RN-07-02). En el modelo lógico se guardaba el símbolo ('>='); aquí
 * se persiste el nombre del enum (CLAUDE.md §5.2).
 */
public enum ComparisonOperator {
    GTE(">="),
    LTE("<="),
    GT(">"),
    LT("<"),
    EQ("=");

    private final String symbol;

    ComparisonOperator(String symbol) {
        this.symbol = symbol;
    }

    public String symbol() {
        return symbol;
    }

    public boolean evaluate(BigDecimal measured, BigDecimal threshold) {
        int cmp = measured.compareTo(threshold);
        return switch (this) {
            case GTE -> cmp >= 0;
            case LTE -> cmp <= 0;
            case GT -> cmp > 0;
            case LT -> cmp < 0;
            case EQ -> cmp == 0;
        };
    }
}
