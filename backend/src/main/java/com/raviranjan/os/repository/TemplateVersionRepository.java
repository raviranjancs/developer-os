package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.TemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, UUID> {
    boolean existsByTemplateIdAndVersion(UUID templateId, int version);
    List<TemplateVersion> findByTemplateIdOrderByVersionDesc(UUID templateId);
}
