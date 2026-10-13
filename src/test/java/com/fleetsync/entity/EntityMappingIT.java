package com.fleetsync.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.repository.AuditLogRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.support.AbstractIntegrationTest;

/** Casos de mapeo especiales de CLAUDE.md §5.2. */
class EntityMappingIT extends AbstractIntegrationTest {

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private VehicleRepository vehicleRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Test
    void auditLog_jsonbValues_roundTrip() {
        AuditLog log = new AuditLog();
        log.setAction(AuditAction.STATUS_CHANGE);
        log.setEntityName("contract");
        log.setEntityId(UUID.randomUUID());
        log.setOldValues(Map.of("status", "PENDIENTE"));
        log.setNewValues(Map.of("status", "ACTIVO", "version", 1));
        UUID id = auditLogRepository.save(log).getId();

        AuditLog reloaded = auditLogRepository.findById(id).orElseThrow();
        String columnType = jdbcClient.sql("""
                SELECT data_type FROM information_schema.columns
                WHERE table_name = 'audit_log' AND column_name = 'new_values'""").query(String.class).single();

        assertThat(reloaded.getOldValues()).containsEntry("status", "PENDIENTE");
        assertThat(reloaded.getNewValues()).containsEntry("status", "ACTIVO").containsEntry("version", 1);
        assertThat(columnType).isEqualTo("jsonb");
    }

    @Test
    void vehicle_update_incrementsVersion() {
        Integer initial = vehicleRepository.findByPlate("QRS-321").orElseThrow().getVersion();

        transactionTemplate.executeWithoutResult(tx -> vehicleRepository.findByPlate("QRS-321").orElseThrow()
                .setDailyRate(new BigDecimal("125.00")));

        Vehicle updated = vehicleRepository.findByPlate("QRS-321").orElseThrow();
        assertThat(updated.getVersion()).isEqualTo(initial + 1);
        assertThat(updated.getDailyRate()).isEqualByComparingTo("125.00");
    }

    @Test
    void enumColumn_rejectsValuesOutsideTheDomain() {
        assertThatThrownBy(() -> jdbcClient.sql("UPDATE vehicle SET status = 'VOLANDO' WHERE plate = 'ABC-123'").update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void role_permissions_loadThroughJoinTable() {
        transactionTemplate.executeWithoutResult(tx -> {
            Role operator = roleRepository.findByCode(RoleCode.OPERADOR).orElseThrow();

            assertThat(operator.getPermissions())
                    .extracting(Permission::getCode)
                    .contains("vehicle.read", "contract.approve")
                    .doesNotContain("user.create", "payment.create");
        });
    }
}
