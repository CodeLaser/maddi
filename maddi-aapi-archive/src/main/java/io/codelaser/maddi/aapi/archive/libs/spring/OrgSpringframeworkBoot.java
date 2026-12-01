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

package io.codelaser.maddi.aapi.archive.libs.spring;

import io.codelaser.maddi.annotation.NotModified;

/**
 * spring-boot (3.4.4), side-loaded (libs/spring, SPRING.md; CodeLaser/maddi-mod#56). SpringApplication.run reads
 * the command-line arguments it is given.
 */
public class OrgSpringframeworkBoot {
    public static final String PACKAGE_NAME = "org.springframework.boot";

    //public class org.springframework.boot.SpringApplication
    class SpringApplication$ {
        org.springframework.context.ConfigurableApplicationContext run(@NotModified java.lang.String... p0) { return null; }
        static org.springframework.context.ConfigurableApplicationContext run(java.lang.Class<?> p0, @NotModified java.lang.String... p1) { return null; }
        static org.springframework.context.ConfigurableApplicationContext run(java.lang.Class<?>[] p0, @NotModified java.lang.String[] p1) { return null; }
    }
}
