package com.example.promptregistry;

import io.langfuse.Langfuse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class PromptRegistryService {
    private static final Logger log = LoggerFactory.getLogger(PromptRegistryService.class);
    private final Langfuse langfuse;

    private static class CacheEntry {
        final String value;
        final long expiryTime;

        CacheEntry(String value, long ttlMs) {
            this.value = value;
            this.expiryTime = System.currentTimeMillis() + ttlMs;
        }

        boolean isExpired() {
            return System.currentTimeMillis() > expiryTime;
        }
    }

    private final Map<String, CacheEntry> promptCache = new ConcurrentHashMap<>();
    private static final long CACHE_TTL_MS = 60000; 

    private static final String DEFAULT_FALLBACK_PROMPT = 
        "Chào bạn {{user_name}}, số dư tài khoản của bạn hiện tại là {{current_balance}} VND. " +
        "Theo quy tắc bảo mật {{bank_policy}}, vui lòng không chia sẻ mã OTP với bất kỳ ai.";

    public PromptRegistryService(Langfuse langfuse) {
        this.langfuse = langfuse;
    }

    public String getPrompt(String promptName, Map<String, Object> variables) {
        String rawPrompt = getRawPromptWithCacheAndFallback(promptName);
        return compilePrompt(rawPrompt, variables);
    }

    private String getRawPromptWithCacheAndFallback(String promptName) {
        CacheEntry entry = promptCache.get(promptName);
        if (entry != null && !entry.isExpired()) {
            log.info("[CACHE HIT] Lấy prompt '{}' từ local cache (latency 0ms)", promptName);
            return entry.value;
        }

        try {
            log.info("[REMOTE FETCH] Fetching prompt '{}' từ Langfuse server...", promptName);
            String fetchedPrompt = langfuse.getPrompt(promptName).getPrompt();
            log.info("[REMOTE SUCCESS] Đã tải thành công prompt '{}' từ Langfuse.", promptName);
            promptCache.put(promptName, new CacheEntry(fetchedPrompt, CACHE_TTL_MS));
            return fetchedPrompt;
        } catch (Exception e) {
            log.error("[FALLBACK ENABLED] Không thể tải prompt '{}' từ Langfuse: {}. Sử dụng fallback prompt mặc định.", promptName, e.getMessage());
            return DEFAULT_FALLBACK_PROMPT;
        }
    }

    private String compilePrompt(String template, Map<String, Object> variables) {
        String result = template;
        for (Map.Entry<String, Object> entry : variables.entrySet()) {
            String placeholder = "{{" + entry.getKey() + "}}";
            if (result.contains(placeholder)) {
                result = result.replace(placeholder, String.valueOf(entry.getValue()));
            }
        }
        return result;
    }
}