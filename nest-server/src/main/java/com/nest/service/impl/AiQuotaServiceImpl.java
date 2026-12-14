package com.nest.service.impl;

import com.nest.service.AiQuotaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class AiQuotaServiceImpl implements AiQuotaService {

    /** 配额计数保留到次日过后 1 天；INCR 与 EXPIRE 原子执行，避免计数 key 永久无 TTL。 */
    private static final long QUOTA_TTL_SECONDS = Duration.ofDays(2).toSeconds();

    private static final DefaultRedisScript<Long> INCR_WITH_TTL = new DefaultRedisScript<>(
            "local c = redis.call('INCR', KEYS[1]) "
                    + "if redis.call('TTL', KEYS[1]) < 0 then redis.call('EXPIRE', KEYS[1], ARGV[1]) end "
                    + "return c",
            Long.class);

    private final StringRedisTemplate redisTemplate;

    @Override
    public boolean tryAcquire(Long tenantId, int dailyLimit) {
        if (tenantId == null || dailyLimit <= 0) {
            return true;
        }
        String key = "nest:ai:quota:" + tenantId + ":" + LocalDate.now();
        try {
            Long count = redisTemplate.execute(INCR_WITH_TTL, List.of(key), String.valueOf(QUOTA_TTL_SECONDS));
            boolean allowed = count == null || count <= dailyLimit;
            if (!allowed) {
                log.warn("AI 每日配额已用完: tenantId={}, count={}, limit={}", tenantId, count, dailyLimit);
            }
            return allowed;
        } catch (Exception e) {

            log.warn("AI 配额检查失败，放行本次请求: tenantId={}, {}", tenantId, e.getMessage());
            return true;
        }
    }
}
