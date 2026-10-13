-- ---------------------------------------------------------------------
-- Secuencias de correlativos de negocio (CLAUDE.md §5.2).
-- Se ejecuta en cada arranque después de que Hibernate crea las tablas
-- (spring.jpa.defer-datasource-initialization=true), por eso usa IF NOT EXISTS.
-- Los valores iniciales dejan espacio para los números usados por el seed.
-- ---------------------------------------------------------------------

-- CTR-<año>-<6 dígitos>  (seed hasta CTR-2026-001042)
CREATE SEQUENCE IF NOT EXISTS contract_number_seq START WITH 1100;

-- Correlativos por serie de comprobante  (seed B001 hasta 889)
CREATE SEQUENCE IF NOT EXISTS invoice_seq_b001 START WITH 1000;
CREATE SEQUENCE IF NOT EXISTS invoice_seq_f001 START WITH 1;

-- REC-<5+ dígitos>  (seed hasta REC-00234)
CREATE SEQUENCE IF NOT EXISTS payment_receipt_seq START WITH 1000;
