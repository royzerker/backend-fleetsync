package com.fleetsync.service.impl;

import java.time.LocalDate;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.entity.Client;
import com.fleetsync.entity.enums.ClientPaymentStatus;
import com.fleetsync.entity.enums.ClientStatus;
import com.fleetsync.exception.BusinessRuleException;
import com.fleetsync.exception.ResourceNotFoundException;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.service.ClientDelinquencyService;
import com.fleetsync.service.ClientEligibilityService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ClientEligibilityServiceImpl implements ClientEligibilityService {

    private final ClientRepository clientRepository;
    private final ClientDelinquencyService delinquencyService;

    @Override
    @Transactional(readOnly = true)
    public void requireEligible(UUID clientId, LocalDate contractEndDate) {
        Client client = clientRepository.findById(clientId)
                .orElseThrow(() -> ResourceNotFoundException.of("Cliente", clientId));
        if (client.getStatus() != ClientStatus.ACTIVO) {
            throw new BusinessRuleException(CLIENT_BLOCKED,
                    "El cliente está " + client.getStatus().name().toLowerCase() + " y no puede alquilar vehículos.");
        }
        if (delinquencyService.forClient(clientId).paymentStatus() == ClientPaymentStatus.MOROSO) {
            throw new BusinessRuleException(CLIENT_DELINQUENT,
                    "El cliente tiene facturas vencidas pendientes de pago. Regulariza la deuda antes de alquilar.");
        }
        if (!client.hasValidLicenseUntil(contractEndDate)) {
            throw new BusinessRuleException(CLIENT_PROFILE_INCOMPLETE,
                    "La licencia de conducir debe estar registrada y vigente hasta el fin del alquiler.");
        }
    }
}
