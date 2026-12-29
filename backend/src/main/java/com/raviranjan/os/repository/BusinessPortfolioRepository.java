package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessPortfolio;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessPortfolioRepository extends JpaRepository<BusinessPortfolio,UUID> {
 Optional<BusinessPortfolio> findByOwnerId(UUID ownerId);
 Optional<BusinessPortfolio> findBySlugIgnoreCase(String slug);
 boolean existsBySlugIgnoreCaseAndOwnerIdNot(String slug,UUID ownerId);
 List<BusinessPortfolio> findByPublishedAtIsNotNull();
 Optional<BusinessPortfolio> findByOrganizationId(UUID organizationId);
 List<BusinessPortfolio> findByOrganizationIdIn(Collection<UUID> organizationIds);
}
