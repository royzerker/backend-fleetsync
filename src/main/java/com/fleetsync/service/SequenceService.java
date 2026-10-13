package com.fleetsync.service;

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

    long next(BusinessSequence sequence);
}
