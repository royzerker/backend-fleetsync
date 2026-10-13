package com.fleetsync.service.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fleetsync.dto.request.AuditLogFilter;
import com.fleetsync.dto.response.AuditLogResponse;
import com.fleetsync.dto.response.PageResponse;
import com.fleetsync.entity.AuditLog;
import com.fleetsync.entity.enums.AuditAction;
import com.fleetsync.mapper.AuditLogMapper;
import com.fleetsync.repository.AuditLogRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.security.CurrentUserProvider;
import com.fleetsync.security.UserPrincipal;
import com.fleetsync.service.AuditService;

import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final AuditLogRepository auditLogRepository;
    private final UserAccountRepository userRepository;
    private final CurrentUserProvider currentUserProvider;
    private final AuditLogMapper auditLogMapper;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, String entityName, UUID entityId, Map<String, Object> oldValues,
            Map<String, Object> newValues) {
        UUID actorId = currentUserProvider.find().map(UserPrincipal::id).orElse(null);
        recordAs(actorId, action, entityName, entityId, oldValues, newValues);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordAs(UUID actorUserId, AuditAction action, String entityName, UUID entityId,
            Map<String, Object> oldValues, Map<String, Object> newValues) {
        AuditLog log = new AuditLog();
        if (actorUserId != null) {
            log.setUserAccount(userRepository.getReferenceById(actorUserId));
        }
        log.setAction(action);
        log.setEntityName(entityName);
        log.setEntityId(entityId);
        log.setOldValues(oldValues);
        log.setNewValues(newValues);
        log.setIpAddress(currentIpAddress());
        auditLogRepository.save(log);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> search(AuditLogFilter filter, Pageable pageable) {
        return PageResponse.from(auditLogRepository.findAll(toSpecification(filter), pageable),
                auditLogMapper::toResponse);
    }

    private static Specification<AuditLog> toSpecification(AuditLogFilter filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (filter.userId() != null) {
                predicates.add(cb.equal(root.get("userAccount").get("id"), filter.userId()));
            }
            if (filter.entityName() != null && !filter.entityName().isBlank()) {
                predicates.add(cb.equal(root.get("entityName"), filter.entityName().trim()));
            }
            if (filter.entityId() != null) {
                predicates.add(cb.equal(root.get("entityId"), filter.entityId()));
            }
            if (filter.action() != null) {
                predicates.add(cb.equal(root.get("action"), filter.action()));
            }
            if (filter.from() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from()));
            }
            if (filter.to() != null) {
                predicates.add(cb.lessThan(root.get("createdAt"), filter.to()));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    private static String currentIpAddress() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest().getRemoteAddr();
        }
        return null;
    }
}
