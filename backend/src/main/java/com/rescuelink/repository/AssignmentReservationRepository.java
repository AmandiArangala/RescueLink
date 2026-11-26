package com.rescuelink.repository;

import com.rescuelink.entity.Ambulance;
import com.rescuelink.entity.Ambulance.AmbulanceStatus;
import com.rescuelink.entity.Assignment.AssignmentStatus;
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

    /**
     * Undo a reservation: move an ambulance from {@code ASSIGNED} back to
     * {@code AT_HOSPITAL} when an operator declines or the response window
     * elapses (api-contract section 8, step 7). Reachability is not checked -
     * a reserved ambulance that became unreachable must still be freed. The
     * conditional {@code status = ASSIGNED} guard makes repeated releases a
     * no-op, so a late decline racing a timeout cannot double-flip the status.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Ambulance a
               SET a.status = :atHospital, a.updatedAt = :now
             WHERE a.id = :id
               AND a.status = :assigned
            """)
    int release(@Param("id") String ambulanceId,
                @Param("atHospital") AmbulanceStatus atHospital,
                @Param("assigned") AmbulanceStatus assigned,
                @Param("now") Instant now);

    /**
     * Settle an assignment that is still {@code AWAITING_RESPONSE}. Like
     * {@link #reserve}, this is a single conditional UPDATE: when a decline, a
     * timeout or an accept race for the same assignment, exactly one of them
     * changes the row, and every other caller sees {@code 0} and backs off.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Assignment a
               SET a.status = :outcome, a.respondedAt = :now
             WHERE a.id = :id
               AND a.status = :awaiting
            """)
    int settle(@Param("id") Long assignmentId,
               @Param("outcome") AssignmentStatus outcome,
               @Param("awaiting") AssignmentStatus awaiting,
               @Param("now") Instant now);
}
