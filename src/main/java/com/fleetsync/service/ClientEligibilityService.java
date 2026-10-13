package com.fleetsync.service;

import java.time.LocalDate;
import java.util.UUID;

public interface ClientEligibilityService {
    String CLIENT_BLOCKED = "CLIENT_BLOCKED";
    String CLIENT_DELINQUENT = "CLIENT_DELINQUENT";
    String CLIENT_PROFILE_INCOMPLETE = "CLIENT_PROFILE_INCOMPLETE";

    void requireEligible(UUID clientId, LocalDate contractEndDate);
}
