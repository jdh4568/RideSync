package com.ridesync.server;

import com.ridesync.server.entity.*;
import com.ridesync.server.repository.*;
import com.ridesync.server.service.HomeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class HomeQueryIntegrationTests {
    @Autowired UserRepository users;
    @Autowired RidingGroupRepository groups;
    @Autowired RideSessionRepository rides;
    @Autowired RideSessionMemberRepository members;
    @Autowired HomeService home;

    @Test void aggregatesAllFinishedPersonalRecordsAndLimitsRecentWithStableOrder() {
        var me = user();
        var other = user();
        var group = group(me);
        var oldest = ride(group, "FINISHED", "2026-11-20T00:00:00Z");
        record(oldest, me, "10.25", "20.00");
        record(oldest, other, "999.00", "99.00");
        var second = ride(group, "FINISHED", "2026-11-21T00:00:00Z");
        record(second, me, "20.25", "30.00");
        var third = ride(group, "FINISHED", "2026-11-24T16:00:00Z");
        record(third, me, "0.00", "0.00");
        var newest = ride(group, "FINISHED", "2026-11-24T16:00:00Z");
        record(newest, me, null, null);
        record(ride(group, "RIDING", "2026-11-26T00:00:00Z"), me, "500.00", "50.00");
        record(ride(group, "READY", "2026-11-27T00:00:00Z"), me, "500.00", "50.00");
        members.flush();

        var result = home.getHome(me.getId());
        assertEquals(0, new BigDecimal("30.50").compareTo(result.totalDistance()));
        assertEquals(new BigDecimal("16.67"), result.averageSpeed());
        assertEquals(4, result.totalRides());
        assertEquals(LocalDate.of(2026, 11, 25), result.lastRideDate());
        assertEquals(java.util.List.of(newest.getId(), third.getId(), second.getId()),
                result.recentRides().stream().map(r -> r.rideSessionId()).toList());
        var latest = result.recentRides().get(0);
        assertEquals("홈 조회 검증", latest.groupName());
        assertEquals(LocalDateTime.of(2026, 11, 25, 1, 0), latest.startedAt());
        assertNull(latest.distance());
        assertNull(latest.averageSpeed());
        assertEquals(1, home.getHome(other.getId()).totalRides());
        assertEquals(0, new BigDecimal("999").compareTo(home.getHome(other.getId()).totalDistance()));
    }

    @Test void emptyHistoryReturnsZerosNullDateAndEmptyList() {
        var result = home.getHome(user().getId());
        assertEquals(0, result.totalDistance().signum());
        assertEquals(0, result.averageSpeed().signum());
        assertEquals(0, result.totalRides());
        assertNull(result.lastRideDate());
        assertTrue(result.recentRides().isEmpty());
    }

    @Test void unsavedFinishedRecordCountsAndNextGetReflectsSavedValues() {
        var me = user();
        var ride = ride(group(me), "FINISHED", "2026-11-24T16:00:00Z");
        var entry = record(ride, me, null, null);
        members.flush();
        var before = home.getHome(me.getId());
        assertEquals(1, before.totalRides());
        assertEquals(0, before.totalDistance().signum());
        assertEquals(0, before.averageSpeed().signum());
        assertNotNull(before.lastRideDate());
        assertNull(before.recentRides().get(0).distance());
        entry.setDistance(new BigDecimal("12.34"));
        entry.setAverageSpeed(new BigDecimal("23.45"));
        members.flush();
        var after = home.getHome(me.getId());
        assertEquals(0, new BigDecimal("12.34").compareTo(after.totalDistance()));
        assertEquals(new BigDecimal("23.45"), after.averageSpeed());
        assertEquals(new BigDecimal("12.34"), after.recentRides().get(0).distance());
    }

    private User user() {
        var u = new User();
        String name = UUID.randomUUID().toString();
        u.setLoginId(name); u.setNickname(name); u.setPassword("test-only"); u.setCreatedAt(Instant.now());
        return users.save(u);
    }

    private RidingGroup group(User owner) {
        var g = new RidingGroup();
        g.setOwner(owner); g.setGroupName("홈 조회 검증"); g.setMaxMembers(10); g.setCreatedAt(Instant.now());
        return groups.save(g);
    }

    private RideSession ride(RidingGroup group, String status, String started) {
        var r = new RideSession();
        r.setGroup(group); r.setLeader(group.getOwner()); r.setStatus(status);
        r.setStartedAt(Instant.parse(started)); r.setCreatedAt(Instant.parse(started));
        if (status.equals("FINISHED")) r.setEndedAt(Instant.parse(started).plusSeconds(3600));
        return rides.save(r);
    }

    private RideSessionMember record(RideSession ride, User user, String distance, String speed) {
        var m = new RideSessionMember();
        m.setRideSession(ride); m.setUser(user); m.setRole("MEMBER"); m.setJoinedAt(ride.getStartedAt());
        m.setDistance(distance == null ? null : new BigDecimal(distance));
        m.setAverageSpeed(speed == null ? null : new BigDecimal(speed));
        return members.save(m);
    }
}
