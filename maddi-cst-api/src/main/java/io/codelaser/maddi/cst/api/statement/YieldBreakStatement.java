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
package io.codelaser.maddi.cst.api.statement;

/**
 * An iterator's {@code yield break;} (C#): the sequence the method returns ends here (CodeLaser/maddi#239), as the end
 * of the method's body ends it.
 */
public interface YieldBreakStatement extends Statement {

    interface Builder extends Statement.Builder<Builder> {
        YieldBreakStatement build();
    }

    String NAME = "yieldBreak";

    @Override
    default String name() {
        return NAME;
    }
}
