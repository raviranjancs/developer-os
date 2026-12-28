package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.UserAvatar;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserAvatarRepository extends JpaRepository<UserAvatar, UUID> {
    Optional<UserAvatar> findFirstByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    java.util.List<UserAvatar> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);
    default Optional<UserAvatar> findByOwnerId(UUID ownerId) {
        return findFirstByOwnerIdOrderByCreatedAtAsc(ownerId);
    }
    boolean existsByOwnerId(UUID ownerId);
    void deleteByOwnerId(UUID ownerId);
}
