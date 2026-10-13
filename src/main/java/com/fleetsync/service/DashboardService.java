package com.fleetsync.service;

import com.fleetsync.dto.response.DashboardResponses.DashboardResponse;

public interface DashboardService {
    DashboardResponse get();

    void invalidate();
}
