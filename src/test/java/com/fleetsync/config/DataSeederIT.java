package com.fleetsync.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.fleetsync.security.PermissionCatalog;
import com.fleetsync.support.AbstractIntegrationTest;

class DataSeederIT extends AbstractIntegrationTest {

    @Autowired
    private DataSeeder dataSeeder;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void run_seedsPermissionMatrixFromReadme() {
        assertThat(count("permission")).isEqualTo(PermissionCatalog.values().length).isEqualTo(44);
        assertThat(permissionsOf("ADMINISTRADOR")).isEqualTo(44);
        assertThat(permissionsOf("OPERADOR")).isEqualTo(28);
        assertThat(permissionsOf("FINANZAS")).isEqualTo(16);
        assertThat(permissionsOf("CLIENTE")).isEqualTo(5);
    }

    @Test
    void run_seedsMandatoryCatalogs() {
        assertThat(count("role")).isEqualTo(4);
        assertThat(count("vehicle_category")).isEqualTo(5);
        assertThat(count("vehicle_brand")).isEqualTo(4);
        assertThat(count("vehicle_model")).isEqualTo(9);
        assertThat(count("sla_metric")).isEqualTo(4);
        assertThat(count("metric_definition")).isEqualTo(6);
    }

    @Test
    void run_seedsDemoData() {
        assertThat(jdbcClient.sql("""
                SELECT count(*) FROM user_account WHERE email IN
                ('admin@fleetsync.com', 'operador@fleetsync.com', 'finanzas@fleetsync.com', 'carlos@mail.com')""")
                .query(Long.class).single()).isEqualTo(4);
        assertThat(jdbcClient.sql("""
                SELECT count(*) FROM client WHERE document_number IN ('45678912', '41235678', '40098712', '47712398')""")
                .query(Long.class).single()).isEqualTo(4);
        assertThat(count("vehicle")).isEqualTo(5);
        assertThat(count("vehicle_status_history")).isEqualTo(5);
        assertThat(count("contract")).isEqualTo(3);
        assertThat(count("vehicle_inspection")).isEqualTo(3);
        assertThat(count("contract_sla")).isEqualTo(3);
        assertThat(count("invoice")).isEqualTo(2);
        assertThat(count("invoice_item")).isEqualTo(2);
        assertThat(count("payment")).isEqualTo(2);
        assertThat(count("maintenance_record")).isEqualTo(2);
        assertThat(count("alert")).isEqualTo(1);
    }

    @Test
    void run_twice_doesNotDuplicateData() {
        Map<String, Long> before = snapshotCounts();

        dataSeeder.run();

        assertThat(snapshotCounts()).isEqualTo(before);
    }

    @Test
    void run_appliesKnownSeedCorrections() {
        BigDecimal total = jdbcClient.sql("SELECT total_amount FROM contract WHERE contract_number = 'CTR-2026-001042'")
                .query(BigDecimal.class).single();
        long unapproved = jdbcClient.sql("SELECT count(*) FROM contract WHERE approved_at IS NULL")
                .query(Long.class).single();

        assertThat(total).isEqualByComparingTo("3540.00");
        assertThat(unapproved).isZero();
    }

    @Test
    void run_linksClientAccountAndHashesPassword() {
        String hash = jdbcClient.sql("SELECT password_hash FROM user_account WHERE email = 'carlos@mail.com'")
                .query(String.class).single();
        long linked = jdbcClient.sql("""
                SELECT count(*) FROM client c JOIN user_account u ON u.id = c.user_account_id
                WHERE c.document_number = '45678912' AND u.email = 'carlos@mail.com'""")
                .query(Long.class).single();

        assertThat(passwordEncoder.matches("Demo-Test-2026", hash)).isTrue();
        assertThat(linked).isEqualTo(1);
    }

    @Test
    void run_invoiceAmountsMatchSeed() {
        Map<String, Object> invoice = jdbcClient.sql("""
                SELECT i.subtotal, i.tax_amount, i.total_amount, it.line_total
                FROM invoice i JOIN invoice_item it ON it.invoice_id = i.id
                WHERE i.series = 'B001' AND i.sequence_number = 889""")
                .query().singleRow();

        assertThat((BigDecimal) invoice.get("subtotal")).isEqualByComparingTo("1423.73");
        assertThat((BigDecimal) invoice.get("tax_amount")).isEqualByComparingTo("256.27");
        assertThat((BigDecimal) invoice.get("total_amount")).isEqualByComparingTo("1680.00");
        assertThat((BigDecimal) invoice.get("line_total")).isEqualByComparingTo("1423.73");
    }

    private long permissionsOf(String roleCode) {
        return jdbcClient.sql("""
                SELECT count(*) FROM role_permission rp JOIN role r ON r.id = rp.role_id WHERE r.code = :code""")
                .param("code", roleCode)
                .query(Long.class).single();
    }

    private long count(String table) {
        return jdbcClient.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private Map<String, Long> snapshotCounts() {
        return Map.of(
                "permission", count("permission"),
                "role_permission", count("role_permission"),
                "user_account", count("user_account"),
                "vehicle", count("vehicle"),
                "vehicle_status_history", count("vehicle_status_history"),
                "contract", count("contract"),
                "vehicle_inspection", count("vehicle_inspection"),
                "invoice", count("invoice"),
                "payment", count("payment"),
                "alert", count("alert"));
    }
}
