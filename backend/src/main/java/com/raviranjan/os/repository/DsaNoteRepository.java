package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.DsaNote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface DsaNoteRepository extends JpaRepository<DsaNote, UUID> {
    List<DsaNote> findByProblemId(UUID problemId);

    // Phase 10 owner-scoped (DSA module + public snapshot).
    List<DsaNote> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    List<DsaNote> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);

    Optional<DsaNote> findByIdAndOwnerId(UUID id, UUID ownerId);

    List<DsaNote> findByProblemIdAndOwnerId(UUID problemId, UUID ownerId);
}
