package com.ridesync.server.service;

import com.ridesync.server.dto.HomeResponse;
import com.ridesync.server.repository.RideSessionMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeService {
    private static final ZoneId DISPLAY_ZONE = ZoneId.of("Asia/Seoul");
    private final RideSessionMemberRepository members;

    public HomeResponse getHome(Long userId) {
        var statistics = members.summarizeFinishedByUserId(userId);
        BigDecimal average = statistics.getSpeedCount() == 0 ? BigDecimal.ZERO
                : statistics.getSpeedSum().divide(BigDecimal.valueOf(statistics.getSpeedCount()),
                        2, RoundingMode.HALF_UP);
        var recent = members.findRecentFinishedByUserId(userId, PageRequest.of(0, 3)).stream()
                .map(member -> {
                    var ride = member.getRideSession();
                    return new HomeResponse.RecentRide(ride.getId(), ride.getGroup().getGroupName(),
                            ride.getStartedAt() == null ? null : ride.getStartedAt().atZone(DISPLAY_ZONE).toLocalDateTime(),
                            member.getDistance(), member.getAverageSpeed());
                }).toList();
        return new HomeResponse(statistics.getTotalDistance() == null ? BigDecimal.ZERO : statistics.getTotalDistance(),
                average, statistics.getTotalRides(), statistics.getLastStartedAt() == null ? null
                        : statistics.getLastStartedAt().atZone(DISPLAY_ZONE).toLocalDate(), recent);
    }
}
