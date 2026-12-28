package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialMute;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface SocialMuteRepository extends JpaRepository<SocialMute,SocialMute.Id>{
 boolean existsById_MuterIdAndId_MutedId(UUID muterId, UUID mutedId);
 List<SocialMute> findById_MuterIdOrderByCreatedAtDesc(UUID muterId);
 void deleteById_MuterId(UUID muterId);
 void deleteById_MutedId(UUID mutedId);
}
