package com.fleetsync.service;

/**
 * Correlativos de negocio respaldados por secuencias PostgreSQL
 * (definidas en {@code schema-postgresql.sql}).
 */
public interface SequenceService {

    enum BusinessSequence {
        CONTRACT_NUMBER("contract_number_seq"),
        INVOICE_B001("invoice_seq_b001"),
        INVOICE_F001("invoice_seq_f001"),
        PAYMENT_RECEIPT("payment_receipt_seq");

        private final String sequenceName;

        BusinessSequence(String sequenceName) {
            this.sequenceName = sequenceName;
        }

        public String sequenceName() {
            return sequenceName;
        }
    }

    /** Siguiente valor de la secuencia. No es transaccional: un rollback no lo devuelve. */
    long next(BusinessSequence sequence);
}
