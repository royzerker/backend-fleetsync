package com.fleetsync.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.fleetsync.entity.MetricSnapshot;

public interface MetricSnapshotRepository extends JpaRepository<MetricSnapshot, UUID> {
}
