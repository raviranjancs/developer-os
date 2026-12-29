package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.LatexDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface LatexDocumentRepository extends JpaRepository<LatexDocument,UUID>{
 List<LatexDocument> findByOwnerIdAndDeletedAtIsNullOrderByUpdatedAtDesc(UUID ownerId);
 Optional<LatexDocument> findByIdAndOwnerIdAndDeletedAtIsNull(UUID id,UUID ownerId);
 long countByOwnerIdAndDeletedAtIsNull(UUID ownerId);
}
