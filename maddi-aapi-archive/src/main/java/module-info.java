module io.codelaser.maddi.aapi.archive {
    requires ch.qos.logback.classic;
    requires java.datatransfer;
    requires java.desktop;
    requires java.logging;
    requires java.net.http;
    requires static java.sql; // jdk/JavaSql: ResultSet's getters (CodeLaser/maddi-mod#56); parsed, never run
    requires java.xml;
    requires io.codelaser.maddi.support;
    requires org.junit.jupiter.api;
    requires org.slf4j;
    // the Kotlin contracts name kotlin.Pair in a signature; nothing here runs, so it is optional
    requires static kotlin.stdlib;
    // the side-loaded vavr hints (libs/vavr) name vavr types in their signatures; parsed, never run. Not
    // exported and not packed into libs.jar: consumers preload analyzedPackageFiles/libs/vavr explicitly
    requires static io.vavr;
    // the same for the side-loaded Eclipse Collections hints (libs/eclipsecollections)
    requires static org.eclipse.collections.api;
    requires static org.eclipse.collections.impl;
    // the Guava hints (libs/guava, packed into libs.jar since 2026-10-12) name Guava types in their signatures
    requires static com.google.common;
    // the AssertJ hints (libs/assertj, packed into libs.jar like libs/test) name AssertJ types in their signatures
    requires static org.assertj.core;
    // the same for hamcrest (libs/hamcrest) and JUnit's parameterized-test arguments (libs/junitparams)
    requires static org.hamcrest;
    requires static org.junit.jupiter.params;
    requires static junit; // libs/junit4
    requires static org.mockito; // libs/mockito
    requires static org.apache.commons.io; // libs/commonsio
    requires static org.apache.commons.collections4; // libs/commonscollections4, side-loaded
    // the side-loaded server-side hints (CodeLaser/maddi-mod#56): libs/servlet, libs/spring, libs/protobuf, libs/netty
    requires static jakarta.servlet;
    // javax.servlet-api 4.0.1 names no module: it stays on the class path, read through --add-reads (build.gradle.kts)
    requires static spring.jdbc;
    requires static spring.boot;
    requires static spring.context;
    requires static com.google.protobuf;
    requires static io.netty.transport;
    requires static io.netty.common;
    requires static io.netty.buffer;
    requires static com.fasterxml.jackson.databind; // libs/jackson
    requires static com.fasterxml.jackson.core;
    requires static com.fasterxml.jackson.annotation;
    // the kotlinx hints (libs/kotlinx, in libs.jar) name kotlinx and Reactive Streams types in their signatures
    requires static kotlinx.coroutines.core;
    requires static kotlinx.coroutines.reactive;
    requires static org.reactivestreams;
    requires static kotlinx.serialization.core;
    requires static kotlinx.serialization.json;
    requires static kotlinx.datetime;
    requires static org.joda.time; // libs/jodatime
    // libs/jetty: jetty 7 names no module either; on the class path, read through the same --add-reads

    exports io.codelaser.maddi.aapi.archive.jdk;
    exports io.codelaser.maddi.aapi.archive.libs.log;
    exports io.codelaser.maddi.aapi.archive.libs.support;
    exports io.codelaser.maddi.aapi.archive.libs.test;
}