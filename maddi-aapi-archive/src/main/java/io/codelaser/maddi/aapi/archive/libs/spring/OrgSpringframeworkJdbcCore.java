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
 * spring-jdbc (6.2.5), side-loaded (libs/spring, SPRING.md; CodeLaser/maddi-mod#56). JdbcTemplate's queries and
 * updates read their bind arguments ({@code Object... args}, the batch lists) and leave the template as it is: it is
 * a facade over its DataSource. The callbacks are function types, @IgnoreModifications by the convention.
 */
public class OrgSpringframeworkJdbcCore {
    public static final String PACKAGE_NAME = "org.springframework.jdbc.core";

    //public class org.springframework.jdbc.core.JdbcTemplate
    class JdbcTemplate$ {
        @NotModified <T> T execute(org.springframework.jdbc.core.ConnectionCallback<T> p0) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.StatementCallback<T> p0) { return null; }
        @NotModified void execute(java.lang.String p0) { }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1) { return null; }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.RowCallbackHandler p1) { }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, java.lang.Class<T> p1) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, java.lang.Class<T> p1) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0) { return null; }
        @NotModified int update(java.lang.String p0) { return 0; }
        @NotModified int[] batchUpdate(@NotModified java.lang.String... p0) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.PreparedStatementCallback<T> p1) { return null; }
        @NotModified <T> T execute(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementCallback<T> p1) { return null; }
        @NotModified <T> T query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.ResultSetExtractor<T> p2) { return null; }
        @NotModified <T> T query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1) { return null; }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.ResultSetExtractor<T> p2) { return null; }
        @NotModified <T> T query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.ResultSetExtractor<T> p3) { return null; }
        @NotModified <T> T query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.ResultSetExtractor<T> p2) { return null; }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified void query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowCallbackHandler p1) { }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowCallbackHandler p2) { }
        @NotModified void query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowCallbackHandler p3) { }
        @NotModified void query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowCallbackHandler p2) { }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.RowCallbackHandler p1, @NotModified java.lang.Object... p2) { }
        @NotModified <T> java.util.List<T> query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowMapper<T> p3) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowMapper<T> p3) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, java.lang.Class<T> p3) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, java.lang.Class<T> p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, java.lang.Class<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, java.lang.Class<T> p3) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, java.lang.Class<T> p2) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, java.lang.Class<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified int update(org.springframework.jdbc.core.PreparedStatementCreator p0) { return 0; }
        @NotModified int update(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.support.KeyHolder p1) { return 0; }
        @NotModified int update(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1) { return 0; }
        @NotModified int update(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return 0; }
        @NotModified int update(java.lang.String p0, @NotModified java.lang.Object... p1) { return 0; }
        @NotModified int[] batchUpdate(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.BatchPreparedStatementSetter p1, org.springframework.jdbc.support.KeyHolder p2) { return null; }
        @NotModified int[] batchUpdate(java.lang.String p0, org.springframework.jdbc.core.BatchPreparedStatementSetter p1) { return null; }
        @NotModified int[] batchUpdate(java.lang.String p0, @NotModified java.util.List<java.lang.Object[]> p1) { return null; }
        @NotModified int[] batchUpdate(java.lang.String p0, @NotModified java.util.List<java.lang.Object[]> p1, @NotModified int[] p2) { return null; }
        @NotModified <T> int[][] batchUpdate(java.lang.String p0, @NotModified java.util.Collection<T> p1, int p2, org.springframework.jdbc.core.ParameterizedPreparedStatementSetter<T> p3) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.CallableStatementCreator p0, org.springframework.jdbc.core.CallableStatementCallback<T> p1) { return null; }
        @NotModified <T> T execute(java.lang.String p0, org.springframework.jdbc.core.CallableStatementCallback<T> p1) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> call(org.springframework.jdbc.core.CallableStatementCreator p0, @NotModified java.util.List<org.springframework.jdbc.core.SqlParameter> p1) { return null; }
    }

    //public interface org.springframework.jdbc.core.JdbcOperations
    class JdbcOperations$ {
        @NotModified <T> T execute(org.springframework.jdbc.core.ConnectionCallback<T> p0) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.StatementCallback<T> p0) { return null; }
        @NotModified void execute(java.lang.String p0) { }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1) { return null; }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.RowCallbackHandler p1) { }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, java.lang.Class<T> p1) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, java.lang.Class<T> p1) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0) { return null; }
        @NotModified int update(java.lang.String p0) { return 0; }
        @NotModified int[] batchUpdate(@NotModified java.lang.String... p0) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.PreparedStatementCallback<T> p1) { return null; }
        @NotModified <T> T execute(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementCallback<T> p1) { return null; }
        @NotModified <T> T query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1) { return null; }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.ResultSetExtractor<T> p2) { return null; }
        @NotModified <T> T query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.ResultSetExtractor<T> p3) { return null; }
        @NotModified <T> T query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.ResultSetExtractor<T> p2) { return null; }
        @NotModified <T> T query(java.lang.String p0, org.springframework.jdbc.core.ResultSetExtractor<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified void query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowCallbackHandler p1) { }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowCallbackHandler p2) { }
        @NotModified void query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowCallbackHandler p3) { }
        @NotModified void query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowCallbackHandler p2) { }
        @NotModified void query(java.lang.String p0, org.springframework.jdbc.core.RowCallbackHandler p1, @NotModified java.lang.Object... p2) { }
        @NotModified <T> java.util.List<T> query(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowMapper<T> p3) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.List<T> query(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.RowMapper<T> p1) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> java.util.stream.Stream<T> queryForStream(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, org.springframework.jdbc.core.RowMapper<T> p3) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, org.springframework.jdbc.core.RowMapper<T> p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, org.springframework.jdbc.core.RowMapper<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, java.lang.Class<T> p3) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, @NotModified java.lang.Object[] p1, java.lang.Class<T> p2) { return null; }
        @NotModified <T> T queryForObject(java.lang.String p0, java.lang.Class<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> queryForMap(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2, java.lang.Class<T> p3) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, java.lang.Class<T> p2) { return null; }
        @NotModified <T> java.util.List<T> queryForList(java.lang.String p0, java.lang.Class<T> p1, @NotModified java.lang.Object... p2) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified java.util.List<java.util.Map<java.lang.String, java.lang.Object>> queryForList(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return null; }
        @NotModified org.springframework.jdbc.support.rowset.SqlRowSet queryForRowSet(java.lang.String p0, @NotModified java.lang.Object... p1) { return null; }
        @NotModified int update(org.springframework.jdbc.core.PreparedStatementCreator p0) { return 0; }
        @NotModified int update(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.support.KeyHolder p1) { return 0; }
        @NotModified int update(java.lang.String p0, org.springframework.jdbc.core.PreparedStatementSetter p1) { return 0; }
        @NotModified int update(java.lang.String p0, @NotModified java.lang.Object[] p1, @NotModified int[] p2) { return 0; }
        @NotModified int update(java.lang.String p0, @NotModified java.lang.Object... p1) { return 0; }
        @NotModified int[] batchUpdate(java.lang.String p0, org.springframework.jdbc.core.BatchPreparedStatementSetter p1) { return null; }
        @NotModified int[] batchUpdate(org.springframework.jdbc.core.PreparedStatementCreator p0, org.springframework.jdbc.core.BatchPreparedStatementSetter p1, org.springframework.jdbc.support.KeyHolder p2) { return null; }
        @NotModified int[] batchUpdate(java.lang.String p0, @NotModified java.util.List<java.lang.Object[]> p1) { return null; }
        @NotModified int[] batchUpdate(java.lang.String p0, @NotModified java.util.List<java.lang.Object[]> p1, @NotModified int[] p2) { return null; }
        @NotModified <T> int[][] batchUpdate(java.lang.String p0, @NotModified java.util.Collection<T> p1, int p2, org.springframework.jdbc.core.ParameterizedPreparedStatementSetter<T> p3) { return null; }
        @NotModified <T> T execute(org.springframework.jdbc.core.CallableStatementCreator p0, org.springframework.jdbc.core.CallableStatementCallback<T> p1) { return null; }
        @NotModified <T> T execute(java.lang.String p0, org.springframework.jdbc.core.CallableStatementCallback<T> p1) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.Object> call(org.springframework.jdbc.core.CallableStatementCreator p0, @NotModified java.util.List<org.springframework.jdbc.core.SqlParameter> p1) { return null; }
    }
}
