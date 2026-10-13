package com.fleetsync.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.fleetsync.service.SequenceService.BusinessSequence;
import com.fleetsync.support.AbstractIntegrationTest;

class SequenceServiceIT extends AbstractIntegrationTest {

    @Autowired
    private SequenceService sequenceService;

    @Test
    void next_contractNumber_startsAfterSeedAndIncrements() {
        long first = sequenceService.next(BusinessSequence.CONTRACT_NUMBER);
        long second = sequenceService.next(BusinessSequence.CONTRACT_NUMBER);

        assertThat(first).isGreaterThanOrEqualTo(1100);
        assertThat(second).isEqualTo(first + 1);
    }

    @Test
    void next_eachSequence_existsAndIsIndependent() {
        for (BusinessSequence sequence : BusinessSequence.values()) {
            assertThat(sequenceService.next(sequence)).isPositive();
        }
        long f001 = sequenceService.next(BusinessSequence.INVOICE_F001);
        sequenceService.next(BusinessSequence.INVOICE_B001);

        assertThat(sequenceService.next(BusinessSequence.INVOICE_F001)).isEqualTo(f001 + 1);
    }
}
