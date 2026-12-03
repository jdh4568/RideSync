package com.ridesync.server.repository;

import com.ridesync.server.entity.RideSessionMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface RideSessionMemberRepository extends JpaRepository<RideSessionMember, Long> {
    interface HomeStatistics {
        java.math.BigDecimal getTotalDistance();
        java.math.BigDecimal getSpeedSum();
        long getSpeedCount();
        long getTotalRides();
        java.time.Instant getLastStartedAt();
    }

    @org.springframework.data.jpa.repository.Query("""
            select sum(m.distance) as totalDistance, sum(m.averageSpeed) as speedSum,
                   count(m.averageSpeed) as speedCount, count(m) as totalRides,
                   max(r.startedAt) as lastStartedAt
            from RideSessionMember m join m.rideSession r
            where m.user.id = :userId and r.status = 'FINISHED'
            """)
    HomeStatistics summarizeFinishedByUserId(@org.springframework.data.repository.query.Param("userId") Long userId);

    @org.springframework.data.jpa.repository.Query("""
            select m from RideSessionMember m join fetch m.rideSession r join fetch r.group
            where m.user.id = :userId and r.status = 'FINISHED'
            order by r.startedAt desc, r.id desc, m.id desc
            """)
    java.util.List<RideSessionMember> findRecentFinishedByUserId(
            @org.springframework.data.repository.query.Param("userId") Long userId,
            org.springframework.data.domain.Pageable pageable);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select m from RideSessionMember m where m.rideSession.id = :rideId and m.user.id = :userId")
    Optional<RideSessionMember> findForRecordUpdate(
            @org.springframework.data.repository.query.Param("rideId") Long rideId,
            @org.springframework.data.repository.query.Param("userId") Long userId);

    boolean existsByRideSession_IdAndUser_Id(Long rideSessionId, Long userId);

    long countByRideSession_Id(Long rideSessionId);

    Optional<RideSessionMember> findByRideSession_IdAndUser_Id(Long rideSessionId, Long userId);
}
