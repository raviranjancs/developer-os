package com.raviranjan.os.repository;
import com.raviranjan.os.domain.entity.SocialAutoshareSetting;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.UUID;
public interface SocialAutoshareSettingRepository extends JpaRepository<SocialAutoshareSetting,SocialAutoshareSetting.Id>{
 java.util.List<SocialAutoshareSetting> findById_UserId(UUID userId);
}
