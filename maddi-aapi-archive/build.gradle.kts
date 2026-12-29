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



plugins {
    id("java-library-conventions")
}

java {
    sourceCompatibility = JavaVersion.VERSION_25
    targetCompatibility = JavaVersion.VERSION_25
}

dependencies {
    api(project(":maddi-support"))
    implementation(project(":maddi-annotation"))
    // to express contracts for Kotlin library types (kotlin.Pair): parsed, never run -- hence compileOnly
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:2.4.0")
    compileOnly("org.jetbrains.kotlin:kotlin-reflect:2.4.0") // libs/kotlin: kotlin.reflect.full (#268)
    // the side-loaded vavr hints (libs/vavr) name vavr types in their signatures; parsed, never run
    compileOnly("io.vavr:vavr:1.0.1")
    // the same for the side-loaded Eclipse Collections hints (libs/eclipsecollections)
    compileOnly("org.eclipse.collections:eclipse-collections-api:13.0.0")
    compileOnly("org.eclipse.collections:eclipse-collections:13.0.0")
    // and for the Guava hints (libs/guava, in libs.jar); the corpus is a 2026-07 HEAD, 33.6.0 is the release before it
    compileOnly("com.google.guava:guava:33.6.0-jre")
    compileOnly("org.assertj:assertj-core:3.27.7") // libs/assertj (CodeLaser/maddi#116)
    compileOnly("org.hamcrest:hamcrest:2.2") // libs/hamcrest
    compileOnly("org.junit.jupiter:junit-jupiter-params:6.0.3") // libs/junitparams
    // libs/junit4: org.junit.Assert and junit.framework (#304); hamcrest 2.2 above has the Matcher of assertThat
    compileOnly("junit:junit:4.13.2") { exclude(group = "org.hamcrest") }
    compileOnly("org.mockito:mockito-core:5.23.0") // libs/mockito
    compileOnly("commons-io:commons-io:2.20.0") // libs/commonsio
    // the side-loaded commons-collections4 hints (libs/commonscollections4, CodeLaser/maddi-mod#56)
    compileOnly("org.apache.commons:commons-collections4:4.5.0")
    // the side-loaded server-side hints (CodeLaser/maddi-mod#56): libs/servlet, libs/spring, libs/protobuf, libs/netty
    compileOnly("jakarta.servlet:jakarta.servlet-api:6.0.0")
    compileOnly("javax.servlet:javax.servlet-api:4.0.1")
    compileOnly("org.springframework:spring-jdbc:6.2.5")
    compileOnly("org.springframework.boot:spring-boot:3.4.4")
    compileOnly("com.google.protobuf:protobuf-java:3.25.5")
    compileOnly("io.netty:netty-transport:4.1.53.Final")
    compileOnly("com.fasterxml.jackson.core:jackson-databind:2.20.2") // libs/jackson
    // and for the kotlinx hints (libs/kotlinx, in libs.jar): the versions the Exposed corpus resolves (2026-11-15)
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:1.11.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-reactive:1.11.0")
    compileOnly("org.reactivestreams:reactive-streams:1.0.4")
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-core-jvm:1.11.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-serialization-json-jvm:1.11.0")
    compileOnly("org.jetbrains.kotlinx:kotlinx-datetime-jvm:0.7.1-0.6.x-compat")
    // and for the joda-time hints (libs/jodatime, in libs.jar): composed from 2.15.0, they serve 1.6 too (JODATIME.md)
    compileOnly("joda-time:joda-time:2.15.0")
    // and for the jetty hints (libs/jetty, in libs.jar): jetty-server and jetty-webapp 7.3.0, with the jetty modules
    // they name; their servlet 2.5 API is left out, javax.servlet-api 4.0.1 above holds every type it has
    compileOnly("org.eclipse.jetty:jetty-webapp:7.3.0.v20110203") { exclude(group = "javax.servlet", module = "servlet-api") }
    compileOnly("org.eclipse.jetty:jetty-jmx:7.3.0.v20110203") // optional in jetty: its *.jmx MBeans extend ObjectMBean
    // and for the commons-configuration hints (libs/commonsconfiguration, in libs.jar): 1.4, with the commons jars it
    // declares; its servlet 2.4 API is left out, javax.servlet-api 4.0.1 above holds every type it has
    compileOnly("commons-configuration:commons-configuration:1.4") { exclude(group = "javax.servlet", module = "servlet-api") }
    implementation("org.junit.jupiter:junit-jupiter-api")
    implementation("ch.qos.logback:logback-classic")
}

// libs/servlet's javax hints (CodeLaser/maddi-mod#56), libs/jetty and libs/commonsconfiguration: javax.servlet-api 4.0.1, jetty 7 and the
// commons 1.x/2.x/3.x jars have neither a module-info nor an
// Automatic-Module-Name, so Gradle leaves it on the class path, which a named module does not read by default
tasks.named<JavaCompile>("compileJava") {
    options.compilerArgs.addAll(listOf("--add-reads", "io.codelaser.maddi.aapi.archive=ALL-UNNAMED"))
}
