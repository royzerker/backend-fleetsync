package com.fleetsync.service;

import java.time.LocalDate;
import java.util.UUID;

/**
 * ¿Puede el cliente solicitar o recibir un contrato? (PRD-02 RN-02-04). Lo usa
 * contratos (PRD-06) al crear, aprobar y entregar.
 */
public interface ClientEligibilityService {

    String CLIENT_BLOCKED = "CLIENT_BLOCKED";
    String CLIENT_DELINQUENT = "CLIENT_DELINQUENT";
    String CLIENT_PROFILE_INCOMPLETE = "CLIENT_PROFILE_INCOMPLETE";

    /**
     * @param contractEndDate la licencia debe estar vigente hasta esta fecha
     * @throws com.fleetsync.exception.BusinessRuleException con {@code CLIENT_BLOCKED},
     *         {@code CLIENT_DELINQUENT} o {@code CLIENT_PROFILE_INCOMPLETE}
     */
    void requireEligible(UUID clientId, LocalDate contractEndDate);
}
