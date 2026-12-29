package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.CodeSnippet;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface CodeSnippetRepository extends JpaRepository<CodeSnippet,UUID>{
 List<CodeSnippet> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);
 Optional<CodeSnippet> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id,UUID ownerId);
 Optional<CodeSnippet> findByShareSlugAndVisibilityAndDeletedAtIsNull(String shareSlug,String visibility);
 boolean existsByShareSlug(String shareSlug);
 long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);
}
