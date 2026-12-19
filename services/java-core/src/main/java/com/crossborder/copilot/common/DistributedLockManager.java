package com.crossborder.copilot.common;

import java.util.Collection;
import java.util.function.Supplier;

/**
 * Distributed lock abstraction supporting lexicographically ordered multi-key locking
 * to prevent cross-warehouse inventory deadlocks.
 */
public interface DistributedLockManager {

    <T> T executeWithOrderedLocks(Collection<String> rawKeys, Supplier<T> action);
}
