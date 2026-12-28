package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.OrganizationMember;
import com.raviranjan.os.domain.enums.OrganizationEnums.OrganizationRole;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationMemberRepository extends JpaRepository<OrganizationMember, UUID> {
    Optional<OrganizationMember> findByOrganizationIdAndUserId(UUID organizationId, UUID userId);
    List<OrganizationMember> findByOrganizationIdOrderByCreatedAtAsc(UUID organizationId);
    List<OrganizationMember> findByUserIdOrderByCreatedAtAsc(UUID userId);
    long countByOrganizationId(UUID organizationId);
    long countByOrganizationIdAndRole(UUID organizationId, OrganizationRole role);
    void deleteByOrganizationId(UUID organizationId);
}
