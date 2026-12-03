package com.ridesync.server.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record HomeResponse(BigDecimal totalDistance, BigDecimal averageSpeed, long totalRides,
                           LocalDate lastRideDate, List<RecentRide> recentRides) {
    public record RecentRide(Long rideSessionId, String groupName, LocalDateTime startedAt,
                             BigDecimal distance, BigDecimal averageSpeed) {}
}
