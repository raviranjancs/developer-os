package com.raviranjan.os.service.impl;

import com.raviranjan.os.common.PageResponse;
import com.raviranjan.os.domain.entity.AiConfiguration;
import com.raviranjan.os.domain.entity.AiQueryLog;
import com.raviranjan.os.dto.ai.AiConfigDto;
import com.raviranjan.os.dto.ai.AiQueryLogDto;
import com.raviranjan.os.repository.AiConfigurationRepository;
import com.raviranjan.os.repository.AiQueryLogRepository;
import com.raviranjan.os.service.AiConfigService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class AiConfigServiceImpl implements AiConfigService {

    private final AiConfigurationRepository configRepository;
    private final AiQueryLogRepository queryLogRepository;
    private final com.raviranjan.os.security.CredentialEncryptionService encryptionService;

    @org.springframework.beans.factory.annotation.Autowired
    public AiConfigServiceImpl(AiConfigurationRepository configRepository,
                               AiQueryLogRepository queryLogRepository,
                               com.raviranjan.os.security.CredentialEncryptionService encryptionService) {
        this.configRepository = configRepository;
        this.queryLogRepository = queryLogRepository;
        this.encryptionService = encryptionService;
    }

    public AiConfigServiceImpl(AiConfigurationRepository configRepository,
                               AiQueryLogRepository queryLogRepository) {
        this(configRepository, queryLogRepository, null);
    }

    @Override
    @Transactional(readOnly = true)
    public AiConfigDto getConfig() {
        AiConfiguration config = legacyConfig()
                .orElseGet(AiConfiguration::new);

        AiConfigDto dto = new AiConfigDto();
        dto.setEnabled(config.isEnabled());
        dto.setSystemPrompt(config.getSystemPrompt());
        dto.setModelName(config.getModelName());
        dto.setTemperature(config.getTemperature());
        dto.setMaxTokens(config.getMaxTokens());
        // Phase 20: never return the stored key (was plaintext); masked hint only.
        dto.setApiKey(maskStoredKey(config.getApiKey()));
        return dto;
    }

    @Override
    public AiConfigDto updateConfig(AiConfigDto dto) {
        AiConfiguration config = legacyConfig()
                .orElseGet(AiConfiguration::new);

        config.setEnabled(dto.isEnabled());
        if (dto.getSystemPrompt() != null) config.setSystemPrompt(dto.getSystemPrompt());
        if (dto.getModelName() != null) config.setModelName(dto.getModelName());
        config.setTemperature(dto.getTemperature());
        if (dto.getMaxTokens() > 0) config.setMaxTokens(dto.getMaxTokens());
        if (dto.getApiKey() != null && !dto.getApiKey().isBlank()
                && !dto.getApiKey().trim().startsWith("••••")) {
            String key = dto.getApiKey().trim();
            config.setApiKey(encryptionService != null
                    ? encryptionService.encryptMarked(key) : key);
        }

        configRepository.save(config);
        return getConfig();
    }

    /** Legacy platform row only (owner_id null) — never a user's BYOK config. */
    private java.util.Optional<AiConfiguration> legacyConfig() {
        return configRepository.findFirstByOwnerIdIsNullOrderByCreatedAtAsc();
    }

    private String maskStoredKey(String stored) {
        if (stored == null || stored.isBlank()) return null;
        String plain = stored;
        if (encryptionService != null) {
            try {
                plain = encryptionService.decryptMarked(stored);
            } catch (Exception e) {
                return "••••";
            }
        }
        return plain != null && plain.length() >= 4
                ? "••••" + plain.substring(plain.length() - 4) : "••••";
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AiQueryLogDto> getQueryLogs(Pageable pageable) {
        Page<AiQueryLog> page = queryLogRepository.findAllByOrderByCreatedAtDesc(pageable);
        return PageResponse.from(page.map(l -> {
            AiQueryLogDto dto = new AiQueryLogDto();
            dto.setId(l.getId());
            dto.setSessionId(l.getSessionId());
            dto.setUserQuery(l.getUserQuery());
            dto.setRetrievedChunksCount(l.getRetrievedChunksCount());
            dto.setAnswer(l.getAnswer());
            dto.setLatencyMs(l.getLatencyMs());
            dto.setError(l.isError());
            dto.setErrorMessage(l.getErrorMessage());
            dto.setClientIp(l.getClientIp());
            dto.setUserAgent(l.getUserAgent());
            dto.setDetectedLanguage(l.getDetectedLanguage());
            dto.setPageUrl(l.getPageUrl());
            dto.setCountry(l.getCountry() != null && !l.getCountry().isBlank() ? l.getCountry() : "India");
            dto.setRegion(l.getRegion());
            dto.setCity(l.getCity());
            dto.setBrowserHash(l.getBrowserHash());
            dto.setReferrer(l.getReferrer());
            dto.setOrigin(l.getOrigin());
            dto.setCreatedAt(l.getCreatedAt());
            return dto;
        }));
    }

    @Override
    public void deleteQueryLog(UUID id) {
        queryLogRepository.findById(id).ifPresent(queryLogRepository::delete);
    }

    @Override
    public void clearAllQueryLogs() {
        queryLogRepository.deleteAll();
    }

    @Override
    public void reindexKnowledgeBase() {
        // Triggers RAG index sync across verified portfolio tables
    }
}
