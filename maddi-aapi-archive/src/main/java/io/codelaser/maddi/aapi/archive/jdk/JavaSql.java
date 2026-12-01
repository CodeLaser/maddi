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

/*
 CodeLaser/maddi-mod#56: the getters of java.sql.ResultSet read the current row; without a hint each one counted as
 modifying the result set. next() and the other cursor moves, the updaters, and the getters that hand out a stream,
 a reader or a LOB (whose reading may consume the column) are not listed: they keep the modifying default.
 */
public class JavaSql {
    public static final String PACKAGE_NAME = "java.sql";

    //public interface java.sql.ResultSet extends java.sql.Wrapper, java.lang.AutoCloseable
    class ResultSet$ {
        @NotModified String getString(int columnIndex) { return null; }
        @NotModified String getString(String columnLabel) { return null; }
        @NotModified boolean getBoolean(int columnIndex) { return false; }
        @NotModified boolean getBoolean(String columnLabel) { return false; }
        @NotModified byte getByte(int columnIndex) { return 0; }
        @NotModified byte getByte(String columnLabel) { return 0; }
        @NotModified short getShort(int columnIndex) { return 0; }
        @NotModified short getShort(String columnLabel) { return 0; }
        @NotModified int getInt(int columnIndex) { return 0; }
        @NotModified int getInt(String columnLabel) { return 0; }
        @NotModified long getLong(int columnIndex) { return 0; }
        @NotModified long getLong(String columnLabel) { return 0; }
        @NotModified float getFloat(int columnIndex) { return 0; }
        @NotModified float getFloat(String columnLabel) { return 0; }
        @NotModified double getDouble(int columnIndex) { return 0; }
        @NotModified double getDouble(String columnLabel) { return 0; }
        @NotModified byte[] getBytes(int columnIndex) { return null; }
        @NotModified byte[] getBytes(String columnLabel) { return null; }
        @NotModified java.sql.Date getDate(int columnIndex) { return null; }
        @NotModified java.sql.Date getDate(String columnLabel) { return null; }
        @NotModified java.sql.Time getTime(int columnIndex) { return null; }
        @NotModified java.sql.Time getTime(String columnLabel) { return null; }
        @NotModified java.sql.Timestamp getTimestamp(int columnIndex) { return null; }
        @NotModified java.sql.Timestamp getTimestamp(String columnLabel) { return null; }
        @NotModified Object getObject(int columnIndex) { return null; }
        @NotModified Object getObject(String columnLabel) { return null; }
        @NotModified java.math.BigDecimal getBigDecimal(int columnIndex) { return null; }
        @NotModified java.math.BigDecimal getBigDecimal(String columnLabel) { return null; }
        @NotModified java.net.URL getURL(int columnIndex) { return null; }
        @NotModified java.net.URL getURL(String columnLabel) { return null; }
        @NotModified String getNString(int columnIndex) { return null; }
        @NotModified String getNString(String columnLabel) { return null; }
        @NotModified boolean wasNull() { return false; }
        @NotModified int findColumn(String columnLabel) { return 0; }
        @NotModified java.sql.ResultSetMetaData getMetaData() { return null; }
        @NotModified java.sql.Statement getStatement() { return null; }
        @NotModified String getCursorName() { return null; }
        @NotModified int getRow() { return 0; }
        @NotModified boolean isBeforeFirst() { return false; }
        @NotModified boolean isAfterLast() { return false; }
        @NotModified boolean isFirst() { return false; }
        @NotModified boolean isLast() { return false; }
        @NotModified int getType() { return 0; }
        @NotModified int getConcurrency() { return 0; }
        @NotModified int getFetchDirection() { return 0; }
        @NotModified int getFetchSize() { return 0; }
        @NotModified int getHoldability() { return 0; }
        @NotModified boolean isClosed() { return false; }
    }
}
