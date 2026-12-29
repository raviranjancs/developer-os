package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessServiceItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessServiceItemRepository extends JpaRepository<BusinessServiceItem,UUID> {
 List<BusinessServiceItem> findByBusinessIdOrderBySortOrderAscCreatedAtAsc(UUID businessId);
 Optional<BusinessServiceItem> findByIdAndOwnerId(UUID id,UUID ownerId);
 Optional<BusinessServiceItem> findByIdAndBusinessId(UUID id,UUID businessId);
 void deleteByBusinessId(UUID businessId);
}
