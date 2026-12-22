package com.cms.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.cms.dto.SystemConfigurationRequest;
import com.cms.dto.SystemConfigurationResponse;
import com.cms.exception.ResourceNotFoundException;
import com.cms.model.SystemConfiguration;
import com.cms.repository.SystemConfigurationRepository;
import com.cms.util.CurrentUserResolver;

@Service
@Transactional(readOnly = true)
public class SystemConfigurationService {

    public static final String SETTLEMENT_OVERRIDE_MAX_AMOUNT_KEY = "finance.settlement_override_max_amount";
    public static final String MASKED_SENTINEL = "********";

    /**
     * Explicit allowlist of non-sensitive feature flags & college branding keys safe for any
     * authenticated user to read via {@code GET /system-configurations/flags}.
     * Never add credentials, secrets, tokens, or internal URLs here.
     */
    public static final Set<String> PUBLIC_FLAG_KEYS = Set.of(
        "onebook.enabled",
        "onebook.allow_cash_in_cms",
        "fee.collection_advance_days",
        "college.name",
        "college.address",
        "college.phone",
        "college.email",
        "college.trust_name",
        "college.registration_number",
        "college.logo_data",
        "college.short_code",
        "college.govt_approval",
        "college.affiliating_university",
        "college.recognition_details",
        "college.website",
        "college.certificate_letterhead_mode",
        "college.certificate_preprinted_top_margin_mm"
    );

    private final SystemConfigurationRepository systemConfigurationRepository;

    @Autowired(required = false)
    private AuditLogService auditLogService;

    @Autowired(required = false)
    private CurrentUserResolver currentUserResolver;

    public SystemConfigurationService(SystemConfigurationRepository systemConfigurationRepository) {
        this.systemConfigurationRepository = systemConfigurationRepository;
    }

    @Transactional
    public SystemConfigurationResponse create(SystemConfigurationRequest request) {
        validateConfigValue(request.configKey(), request.configValue());
        SystemConfiguration config = new SystemConfiguration(
            request.configKey(),
            request.configValue(),
            request.description(),
            request.dataType(),
            request.category(),
            request.isEditable()
        );

        SystemConfiguration saved = systemConfigurationRepository.save(config);
        recordAudit("SYSTEM_CONFIG_CREATED", saved.getId(),
            "Created config " + saved.getConfigKey() + " = " + maskIfSensitive(saved.getConfigKey(), saved.getConfigValue()));
        return toResponse(saved);
    }

    public List<SystemConfigurationResponse> findAll() {
        return systemConfigurationRepository.findAll().stream()
            .map(this::toResponse)
            .toList();
    }

    public Page<SystemConfigurationResponse> findPage(String search, Pageable pageable) {
        Specification<SystemConfiguration> spec = Specification.where(null);
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                cb.like(cb.lower(root.get("configKey")), pattern),
                cb.like(cb.lower(root.get("configValue")), pattern),
                cb.like(cb.lower(root.get("category")), pattern)
            ));
        }
        return systemConfigurationRepository.findAll(spec, pageable).map(this::toResponse);
    }

    public SystemConfigurationResponse findById(Long id) {
        SystemConfiguration config = systemConfigurationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "System configuration not found with id: " + id));
        return toResponse(config);
    }

    public Optional<SystemConfigurationResponse> findByKey(String key) {
        return systemConfigurationRepository.findByConfigKey(key)
            .map(this::toResponse);
    }

    public List<SystemConfigurationResponse> findByCategory(String category) {
        return systemConfigurationRepository.findByCategory(category).stream()
            .map(this::toResponse)
            .toList();
    }

    public String getValueByKey(String key) {
        SystemConfiguration config = systemConfigurationRepository.findByConfigKey(key)
            .orElseThrow(() -> new ResourceNotFoundException(
                "System configuration not found with key: " + key));
        return config.getConfigValue();
    }

    /**
     * Returns only allowlisted, non-sensitive feature flags & public college branding values
     * for screens used by non-settings roles (Refunds, Commissions, Academic Years, Admissions).
     */
    public Map<String, String> getPublicFlags() {
        Map<String, String> flags = new LinkedHashMap<>();
        for (SystemConfiguration cfg : systemConfigurationRepository.findByConfigKeyIn(PUBLIC_FLAG_KEYS)) {
            if (cfg.getConfigKey() != null && PUBLIC_FLAG_KEYS.contains(cfg.getConfigKey()) && cfg.getConfigValue() != null) {
                flags.put(cfg.getConfigKey(), cfg.getConfigValue());
            }
        }
        return flags;
    }

    @Transactional
    public SystemConfigurationResponse update(Long id, SystemConfigurationRequest request) {
        validateConfigValue(request.configKey(), request.configValue());
        SystemConfiguration config = systemConfigurationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "System configuration not found with id: " + id));

        String oldKey = config.getConfigKey();
        String oldValue = config.getConfigValue();
        String effectiveValue = resolveEffectiveValue(request.configKey(), request.configValue(), oldValue);

        config.setConfigKey(request.configKey());
        config.setConfigValue(effectiveValue);
        config.setDescription(request.description());
        config.setDataType(request.dataType());
        config.setCategory(request.category());
        config.setIsEditable(request.isEditable());

        SystemConfiguration updated = systemConfigurationRepository.save(config);
        recordAudit("SYSTEM_CONFIG_UPDATED", updated.getId(),
            "Updated config " + updated.getConfigKey()
                + (oldKey != null && !oldKey.equals(updated.getConfigKey()) ? " (was " + oldKey + ")" : "")
                + ": " + maskIfSensitive(updated.getConfigKey(), oldValue)
                + " -> " + maskIfSensitive(updated.getConfigKey(), updated.getConfigValue()));
        return toResponse(updated);
    }

    @Transactional
    public SystemConfigurationResponse upsert(SystemConfigurationRequest request) {
        validateConfigValue(request.configKey(), request.configValue());
        return systemConfigurationRepository.findByConfigKey(request.configKey())
            .map(existing -> {
                String oldValue = existing.getConfigValue();
                String effectiveValue = resolveEffectiveValue(request.configKey(), request.configValue(), oldValue);
                existing.setConfigValue(effectiveValue);
                if (request.description() != null) existing.setDescription(request.description());
                existing.setDataType(request.dataType());
                existing.setCategory(request.category());
                existing.setIsEditable(request.isEditable());
                SystemConfiguration saved = systemConfigurationRepository.save(existing);
                recordAudit("SYSTEM_CONFIG_UPDATED", saved.getId(),
                    "Updated config " + saved.getConfigKey()
                        + ": " + maskIfSensitive(saved.getConfigKey(), oldValue)
                        + " -> " + maskIfSensitive(saved.getConfigKey(), saved.getConfigValue()));
                return toResponse(saved);
            })
            .orElseGet(() -> {
                SystemConfiguration config = new SystemConfiguration(
                    request.configKey(),
                    request.configValue(),
                    request.description(),
                    request.dataType(),
                    request.category(),
                    request.isEditable()
                );
                SystemConfiguration saved = systemConfigurationRepository.save(config);
                recordAudit("SYSTEM_CONFIG_CREATED", saved.getId(),
                    "Created config " + saved.getConfigKey() + " = " + maskIfSensitive(saved.getConfigKey(), saved.getConfigValue()));
                return toResponse(saved);
            });
    }

    @Transactional
    public void delete(Long id) {
        SystemConfiguration existing = systemConfigurationRepository.findById(id)
            .orElseThrow(() -> new ResourceNotFoundException(
                "System configuration not found with id: " + id));
        systemConfigurationRepository.deleteById(id);
        recordAudit("SYSTEM_CONFIG_DELETED", id,
            "Deleted config " + existing.getConfigKey()
                + " (was " + maskIfSensitive(existing.getConfigKey(), existing.getConfigValue()) + ")");
    }

    private void validateConfigValue(String configKey, String configValue) {
        if (SETTLEMENT_OVERRIDE_MAX_AMOUNT_KEY.equals(configKey)) {
            if (configValue == null || configValue.isBlank()) {
                throw new IllegalArgumentException("Override exposure cap must be a positive number.");
            }
            try {
                BigDecimal amount = new BigDecimal(configValue.trim());
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("Override exposure cap must be greater than zero.");
                }
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Override exposure cap must be a valid positive number.");
            }
        }
    }

    private void recordAudit(String action, Long entityId, String details) {
        if (auditLogService == null) {
            return;
        }
        String actor = currentUserResolver != null ? currentUserResolver.resolve() : "system";
        auditLogService.record(
            actor != null && !actor.isBlank() ? actor : "system",
            action,
            "SystemConfiguration",
            entityId != null ? String.valueOf(entityId) : null,
            details);
    }

    private static boolean isSensitiveKey(String configKey) {
        if (configKey == null) return false;
        String keyLower = configKey.toLowerCase(Locale.ROOT);
        return keyLower.contains("password")
            || keyLower.contains("secret")
            || keyLower.contains("token")
            || keyLower.contains("api_key")
            || keyLower.contains("apikey")
            || keyLower.contains("private_key");
    }

    private static String resolveEffectiveValue(String configKey, String incomingValue, String existingValue) {
        if (isSensitiveKey(configKey) && MASKED_SENTINEL.equals(incomingValue)) {
            return existingValue;
        }
        return incomingValue;
    }

    private String maskIfSensitive(String configKey, String value) {
        if (value == null) return "null";
        if (isSensitiveKey(configKey)) {
            return value.isBlank() ? "" : MASKED_SENTINEL;
        }
        return value;
    }

    private String maskForResponse(String configKey, String value) {
        if (value == null || value.isBlank()) return value;
        return isSensitiveKey(configKey) ? MASKED_SENTINEL : value;
    }

    private SystemConfigurationResponse toResponse(SystemConfiguration config) {
        return new SystemConfigurationResponse(
            config.getId(),
            config.getConfigKey(),
            maskForResponse(config.getConfigKey(), config.getConfigValue()),
            config.getDescription(),
            config.getDataType(),
            config.getCategory(),
            config.getIsEditable(),
            config.getCreatedAt(),
            config.getUpdatedAt()
        );
    }
}
