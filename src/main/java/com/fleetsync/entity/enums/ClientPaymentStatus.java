package com.fleetsync.entity.enums;

/**
 * Situación de pago del cliente (PRD-02 RN-02-03). Se calcula desde las facturas;
 * no se persiste (reemplaza a la vista {@code v_client_delinquency}).
 */
public enum ClientPaymentStatus {
    AL_DIA,
    MOROSO
}
