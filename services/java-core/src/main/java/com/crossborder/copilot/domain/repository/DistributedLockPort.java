package com.crossborder.copilot.domain.repository;

import java.util.Collection;
import java.util.function.Supplier;

/**
 * DDD 领域端口接口 · 排序分布式锁端口（屏蔽底层 Redisson 实现细节）。
 */
public interface DistributedLockPort {

    <T> T executeWithOrderedLocks(Collection<String> rawKeys, Supplier<T> action);
}
