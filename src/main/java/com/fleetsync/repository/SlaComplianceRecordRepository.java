package com.fleetsync.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.SlaComplianceRecord;

public interface SlaComplianceRecordRepository extends JpaRepository<SlaComplianceRecord, UUID> {
}
