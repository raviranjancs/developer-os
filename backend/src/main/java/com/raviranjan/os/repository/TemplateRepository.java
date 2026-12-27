package com.raviranjan.os.repository;

import com.raviranjan.os.domain.entity.Template;
import com.raviranjan.os.domain.enums.TemplateStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TemplateRepository extends JpaRepository<Template, UUID> {
    Optional<Template> findByKey(String key);
    boolean existsByKey(String key);
    List<Template> findByStatusOrderBySortOrderAscNameAsc(TemplateStatus status);
    List<Template> findAllByOrderBySortOrderAscNameAsc();
}
