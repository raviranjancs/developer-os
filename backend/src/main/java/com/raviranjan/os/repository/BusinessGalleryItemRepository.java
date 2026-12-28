package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessGalleryItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessGalleryItemRepository extends JpaRepository<BusinessGalleryItem,UUID> {
 List<BusinessGalleryItem> findByBusinessIdOrderBySortOrderAscCreatedAtAsc(UUID businessId);
 Optional<BusinessGalleryItem> findByIdAndOwnerId(UUID id,UUID ownerId);
 void deleteByBusinessId(UUID businessId);
}
