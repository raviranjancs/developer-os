package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.CodePlayground;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface CodePlaygroundRepository extends JpaRepository<CodePlayground,UUID>{
 List<CodePlayground> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);
 Optional<CodePlayground> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id,UUID ownerId);
 Optional<CodePlayground> findByShareSlugAndVisibilityAndDeletedAtIsNull(String shareSlug,String visibility);
 boolean existsByShareSlug(String shareSlug);
 long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);
}
