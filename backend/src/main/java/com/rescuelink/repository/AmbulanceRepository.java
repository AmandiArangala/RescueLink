package com.rescuelink.repository;

import com.rescuelink.entity.Ambulance;
import java.time.Instant;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface AmbulanceRepository extends JpaRepository<Ambulance, String> {

    /**
     * Member 4 - record a heartbeat by updating ONLY reachability and the last
     * heartbeat time. Saving the whole entity here would overwrite {@code status}
     * with a stale value and clobber a concurrent status change (e.g. an operator
     * accept that just set the unit ON_EMERGENCY). {@code clearAutomatically}
     * detaches the in-memory copy so later mutations to it are not flushed.
     *
     * <p>{@code @Transactional} so the update always runs inside a transaction,
     * even when the scheduled reachability check reaches the repository through a
     * self-invocation that bypasses the service-level transaction proxy.</p>
     */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Ambulance a SET a.reachable = true, a.lastHeartbeatAt = :now WHERE a.id = :id")
    int markReachable(@Param("id") String id, @Param("now") Instant now);

    /** Member 4 - mark a unit unreachable without touching its operational status. */
    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE Ambulance a SET a.reachable = false WHERE a.id = :id")
    int markUnreachable(@Param("id") String id);
}
