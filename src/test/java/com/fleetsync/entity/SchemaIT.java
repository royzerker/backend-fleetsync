package com.fleetsync.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

import com.fleetsync.support.AbstractIntegrationTest;

/** Verifica que Hibernate genera el esquema del modelo lógico + D-03/D-13 (CLAUDE.md §5.2). */
class SchemaIT extends AbstractIntegrationTest {

    private static final List<String> EXPECTED_TABLES = List.of(
            "role", "permission", "role_permission", "user_account", "refresh_token", "password_reset_token",
            "audit_log", "client", "vehicle_brand", "vehicle_model", "vehicle_category", "vehicle",
            "vehicle_image", "vehicle_status_history", "vehicle_telemetry", "maintenance_record", "contract",
            "vehicle_inspection", "sla_metric", "contract_sla", "sla_compliance_record", "invoice", "invoice_item",
            "payment", "alert", "alert_notification", "metric_definition", "metric_snapshot");

    @Autowired
    private JdbcClient jdbcClient;

    @Test
    void schema_containsAllModelTables() {
        List<String> tables = jdbcClient.sql("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'""")
                .query(String.class).list();

        assertThat(tables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);
    }

    @Test
    void schema_usesUuidPrimaryKeys() {
        List<String> nonUuidIds = jdbcClient.sql("""
                SELECT table_name FROM information_schema.columns
                WHERE table_schema = 'public' AND column_name = 'id' AND data_type <> 'uuid'""")
                .query(String.class).list();

        assertThat(nonUuidIds).isEmpty();
    }

    @Test
    void schema_keepsModelConstraintNames() {
        List<String> constraints = jdbcClient.sql("""
                SELECT constraint_name FROM information_schema.table_constraints
                WHERE table_schema = 'public'""")
                .query(String.class).list();

        assertThat(constraints).contains(
                "uq_vehicle_plate", "uq_client_document", "uq_invoice_number", "uq_payment_receipt_number",
                "uq_contract_sla_metric", "uq_vehicle_inspection_contract_type", "uq_alert_notification",
                "fk_contract_vehicle", "fk_contract_approved_by", "fk_invoice_contract", "fk_alert_invoice",
                "fk_role_permission_role", "fk_role_permission_permission");
    }

    @Test
    void schema_keepsModelIndexes() {
        List<String> indexes = jdbcClient.sql("SELECT indexname FROM pg_indexes WHERE schemaname = 'public'")
                .query(String.class).list();

        assertThat(indexes).contains(
                "idx_vehicle_status", "idx_contract_vehicle_dates", "idx_contract_status_end",
                "idx_invoice_status_due", "idx_payment_date", "idx_vehicle_telemetry_vehicle_time",
                "idx_alert_status_created", "idx_audit_log_entity");
    }

    @Test
    void schema_contractHasApprovalColumns() {
        List<String> columns = jdbcClient.sql("""
                SELECT column_name FROM information_schema.columns
                WHERE table_name = 'contract' AND column_name IN ('approved_at', 'approved_by_user_id')""")
                .query(String.class).list();

        assertThat(columns).containsExactlyInAnyOrder("approved_at", "approved_by_user_id");
    }

    @Test
    void schema_timestampsAreTimezoneAware() {
        String type = jdbcClient.sql("""
                SELECT data_type FROM information_schema.columns
                WHERE table_name = 'contract' AND column_name = 'created_at'""")
                .query(String.class).single();

        assertThat(type).isEqualTo("timestamp with time zone");
    }
}
