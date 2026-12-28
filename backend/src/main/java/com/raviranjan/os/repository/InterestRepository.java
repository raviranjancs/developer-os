package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.Interest;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface InterestRepository extends JpaRepository<Interest,UUID>{
 List<Interest> findAllByOrderBySortOrderAscLabelAsc();
 Optional<Interest> findBySlugIgnoreCase(String slug);
 List<Interest> findBySlugInIgnoreCase(Collection<String> slugs);
}
