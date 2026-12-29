package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessProduct;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessProductRepository extends JpaRepository<BusinessProduct,UUID> {
 List<BusinessProduct> findByBusinessIdOrderBySortOrderAscCreatedAtAsc(UUID businessId);
 Optional<BusinessProduct> findByIdAndOwnerId(UUID id,UUID ownerId);
 Optional<BusinessProduct> findByIdAndBusinessId(UUID id,UUID businessId);
 void deleteByBusinessId(UUID businessId);
}
