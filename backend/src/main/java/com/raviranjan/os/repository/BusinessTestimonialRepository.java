package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.BusinessTestimonial;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface BusinessTestimonialRepository extends JpaRepository<BusinessTestimonial,UUID> {
 List<BusinessTestimonial> findByBusinessIdOrderBySortOrderAscCreatedAtAsc(UUID businessId);
 Optional<BusinessTestimonial> findByIdAndOwnerId(UUID id,UUID ownerId);
 void deleteByBusinessId(UUID businessId);
}
