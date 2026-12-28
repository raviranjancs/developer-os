package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.OrganizationInvite;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationInviteStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationInviteRepository extends JpaRepository<OrganizationInvite, UUID> {
    Optional<OrganizationInvite> findByTokenHash(String tokenHash);
    List<OrganizationInvite> findByOrganizationIdOrderByCreatedAtDesc(UUID organizationId);
    List<OrganizationInvite> findByInvitedUserIdOrderByCreatedAtDesc(UUID invitedUserId);
    boolean existsByOrganizationIdAndInvitedUserIdAndStatus(
            UUID organizationId, UUID invitedUserId, OrganizationInviteStatus status);
    void deleteByOrganizationId(UUID organizationId);
}
