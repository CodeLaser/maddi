/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.codelaser.maddi.aapi.archive.jdk;

import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.NotNull;

public class JavaUtilConcurrentLocks {
    public static final String PACKAGE_NAME = "java.util.concurrent.locks";

    // the queries only; locking, unlocking and waiting change the lock's state: modifying, the default

    //public class ReentrantLock implements Lock, Serializable
    class ReentrantLock$ {
        @NotModified int getHoldCount() { return 0; }
        @NotModified boolean isHeldByCurrentThread() { return false; }
        @NotModified boolean isLocked() { return false; }
        @NotModified boolean isFair() { return false; }
        @NotModified boolean hasQueuedThreads() { return false; }
        @NotModified boolean hasQueuedThread(@NotNull @NotModified Thread thread) { return false; }
        @NotModified int getQueueLength() { return 0; }
        @NotModified boolean hasWaiters(@NotModified java.util.concurrent.locks.Condition condition) { return false; }
        @NotModified int getWaitQueueLength(@NotModified java.util.concurrent.locks.Condition condition) { return 0; }
    }

    //public interface ReadWriteLock
    // asking for one of its locks reads; the lock is part of it, so that readLock().lock() modifies it (#306)
    class ReadWriteLock$ {
        @Independent(absent = true) @NotModified java.util.concurrent.locks.Lock readLock() { return null; }
        @Independent(absent = true) @NotModified java.util.concurrent.locks.Lock writeLock() { return null; }
    }

    //public class ReentrantReadWriteLock implements ReadWriteLock, Serializable
    class ReentrantReadWriteLock$ {
        @NotModified int getReadHoldCount() { return 0; }
        @NotModified int getReadLockCount() { return 0; }
        @NotModified int getWriteHoldCount() { return 0; }
        @NotModified boolean isWriteLocked() { return false; }
        @NotModified boolean isWriteLockedByCurrentThread() { return false; }
        @NotModified boolean isFair() { return false; }
        @NotModified boolean hasQueuedThreads() { return false; }
        @NotModified boolean hasQueuedThread(@NotNull @NotModified Thread thread) { return false; }
        @NotModified int getQueueLength() { return 0; }
        @NotModified boolean hasWaiters(@NotModified java.util.concurrent.locks.Condition condition) { return false; }
        @NotModified int getWaitQueueLength(@NotModified java.util.concurrent.locks.Condition condition) { return 0; }
        @Independent(absent = true) @NotModified java.util.concurrent.locks.ReentrantReadWriteLock.ReadLock readLock() { return null; }
        @Independent(absent = true) @NotModified java.util.concurrent.locks.ReentrantReadWriteLock.WriteLock writeLock() { return null; }
    }

    //public abstract class AbstractQueuedSynchronizer extends AbstractOwnableSynchronizer implements Serializable
    // getState() is protected: the shallow analyzer takes hints for public methods only
    class AbstractQueuedSynchronizer$ {
        @NotModified boolean hasQueuedThreads() { return false; }
        @NotModified int getQueueLength() { return 0; }
        @NotModified boolean hasContended() { return false; }
        @NotModified boolean hasQueuedPredecessors() { return false; }
        @NotModified boolean isQueued(@NotModified Thread thread) { return false; }
        @NotModified Thread getFirstQueuedThread() { return null; }
        // new collections, of the threads themselves
        @Independent(hc = true) @NotModified java.util.Collection<Thread> getQueuedThreads() { return null; }
        @Independent(hc = true) @NotModified java.util.Collection<Thread> getExclusiveQueuedThreads() { return null; }
        @Independent(hc = true) @NotModified java.util.Collection<Thread> getSharedQueuedThreads() { return null; }
        @Independent(hc = true) @NotModified java.util.Collection<Thread> getWaitingThreads(@NotModified java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject condition) { return null; }
        @NotModified boolean owns(@NotModified java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject condition) { return false; }
        @NotModified boolean hasWaiters(@NotModified java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject condition) { return false; }
        @NotModified int getWaitQueueLength(@NotModified java.util.concurrent.locks.AbstractQueuedSynchronizer.ConditionObject condition) { return 0; }
    }
}
