package com.crossborder.copilot.common;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class RedissonLockManager implements DistributedLockManager {

    private static final Logger log = LoggerFactory.getLogger(RedissonLockManager.class);
    private static final long WAIT_SECONDS = 5L;
    private static final long LEASE_SECONDS = 15L;

    private final RedissonClient redissonClient;
    private final String keyPrefix;

    public RedissonLockManager(
            RedissonClient redissonClient,
            @Value("${copilot.redis.key-prefix:cb:}") String keyPrefix) {
        this.redissonClient = redissonClient;
        this.keyPrefix = keyPrefix;
    }

    @Override
    public <T> T executeWithOrderedLocks(Collection<String> rawKeys, Supplier<T> action) {
        List<String> sortedKeys = rawKeys.stream()
                .distinct()
                .sorted()
                .map(k -> keyPrefix + "lock:inv:" + k)
                .toList();

        List<RLock> acquired = new ArrayList<>();
        try {
            for (String lockKey : sortedKeys) {
                RLock lock = redissonClient.getLock(lockKey);
                boolean ok = lock.tryLock(WAIT_SECONDS, LEASE_SECONDS, TimeUnit.SECONDS);
                if (!ok) {
                    throw DomainException.conflict("Failed to acquire inventory lock: " + lockKey);
                }
                acquired.add(lock);
            }
            log.debug("acquired_ordered_locks keys={}", sortedKeys);
            return action.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw DomainException.conflict("Interrupted while waiting for distributed lock");
        } finally {
            for (int i = acquired.size() - 1; i >= 0; i--) {
                RLock lock = acquired.get(i);
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            }
        }
    }
}
