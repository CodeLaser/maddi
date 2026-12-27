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
    }

    //public abstract class AbstractQueuedSynchronizer extends AbstractOwnableSynchronizer implements Serializable
    // getState() is protected: the shallow analyzer takes hints for public methods only
    class AbstractQueuedSynchronizer$ {
        @NotModified boolean hasQueuedThreads() { return false; }
        @NotModified int getQueueLength() { return 0; }
    }
}
