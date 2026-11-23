package com.rescuelink.repository;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

/**
 * Member 2 - atomic ambulance reservation for secure dispatch.
 *
 * <p>Kept as a separate interface (rather than editing the shared
 * {@code AmbulanceRepository}) so Member 2's conditional-update query does not
 * collide with other members' repositories when branches merge.</p>
 *
 * <p>Implements the guard from api-contract section 3: an ambulance moves to
 * {@code ASSIGNED} only if it is currently {@code AT_HOSPITAL} and reachable.
 * Because this is a single conditional UPDATE, two dispatchers racing for the
 * same ambulance cannot both win - exactly one update affects a row.</p>
 */
public interface AssignmentReservationRepository extends Repository<Ambulance, String> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Ambulance a
               SET a.status = :assigned, a.updatedAt = :now
             WHERE a.id = :id
               AND a.status = :atHospital
               AND a.reachable = true
            """)
    int reserve(@Param("id") String ambulanceId,
                @Param("assigned") AmbulanceStatus assigned,
                @Param("atHospital") AmbulanceStatus atHospital,
                @Param("now") Instant now);
}
