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


// Type-safe accessors aren't generated for this settings-plugin extension inside the nested
// dependencyResolutionManagement.repositories scope, so import the extension function explicitly.
import org.jetbrains.intellij.platform.gradle.extensions.intellijPlatform

pluginManagement {
    // `java-library-conventions` (formerly buildSrc): an included build, so that the sibling repositories of the
    // split can apply the same conventions (docs/roadmap/split-maddi-into-three-repositories.md, stage 4)
    includeBuild("build-logic")
}

plugins {
    // Adds the IntelliJ Platform repositories at the settings level, required because
    // repositoriesMode is FAIL_ON_PROJECT_REPOS (no per-project repositories allowed). See maddi-intellij.
    id("org.jetbrains.intellij.platform.settings") version "2.18.1"
}

// ⛔ THE JDK FLOOR (CodeLaser/maddi#5). No Gradle toolchain is declared, on purpose: the build compiles on the daemon's
// JDK (CONTRIBUTING.md §Prerequisites), development runs on JDK 26 and 27, and maddi-kotlin-k2 targets 25 because Kotlin
// caps its JVM target there. What was silent is the floor: maddi-run-kotlin compiles at source level 26 and the openjdk
// front end reaches into jdk.compiler internals, so an older JAVA_HOME failed late, in one module, with javac's
// "release version 26 not supported". Refused here, before anything is configured, with the reason.
val minimumJdk = 26
val runningJdk = JavaVersion.current().majorVersion.toInt()
if (runningJdk < minimumJdk) {
    throw GradleException("maddi builds on JDK $minimumJdk or newer; this Gradle daemon runs on JDK $runningJdk "
            + "(${System.getProperty("java.home")}). Point JAVA_HOME (or org.gradle.java.home) at a JDK $minimumJdk+: "
            + "no toolchain is declared, the daemon's JDK is the one that compiles (CONTRIBUTING.md, Prerequisites).")
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        // Kotlin K2 Analysis API ('*-for-ide' artifacts) — not on Maven Central. See maddi-kotlin-k2.
        maven(url = "https://packages.jetbrains.team/maven/p/ij/intellij-dependencies")
        maven(url = "https://www.jetbrains.com/intellij-repository/releases")
        maven(url = "https://cache-redirector.jetbrains.com/intellij-third-party-dependencies")
        // IntelliJ IDEA SDK + marketplace, for the maddi-intellij plugin module.
        intellijPlatform {
            defaultRepositories()
        }
    }
}

include("maddi-aapi-archive")
include("maddi-cst-analysis")
include("maddi-cst-api")
include("maddi-cst-impl")
include("maddi-cst-io")
include("maddi-cst-print")
include("maddi-annotation")
include("maddi-support")
include("maddi-inspection-api")
include("maddi-inspection-integration")
include("maddi-inspection-parser")
include("maddi-inspection-resource")
include("maddi-inspection-openjdk")
include("maddi-graph")
include("maddi-callgraph")
include("maddi-analysis-api")
include("maddi-util")
include("maddi-java-parser")
include("maddi-java-openjdk")
include("maddi-java-bytecode")
include("maddi-kotlin-api")
include("maddi-kotlin-k2")
include("maddi-kotlin-realm")
include("maddi-inspection-kotlin")
include("maddi-inspection-mixed")
include("platform")
include("road-to-immutability")
include("maddi-manual")
include("maddi-run-config")
include("maddi-project-config")
include("maddi-run-rewire")
include("maddi-run-main")
include("maddi-run-openjdk")
include("maddi-run-kotlin")
include("maddi-cst-print-translate")
include("maddi-cst-print-kotlin")
include("maddi-cst-print-csharp")
include("maddi-cst-print-rust")
//include("maddi-run-scanbuild")
