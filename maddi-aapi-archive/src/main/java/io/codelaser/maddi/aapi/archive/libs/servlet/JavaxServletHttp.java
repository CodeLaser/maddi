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

package io.codelaser.maddi.aapi.archive.libs.servlet;

import io.codelaser.maddi.annotation.NotModified;

/**
 * The javax (4.0.1) servlet API, side-loaded (libs/servlet, SERVLET.md; CodeLaser/maddi-mod#56). The request's and the
 * response's getters read: without hints {@code request.getParameter("id")} counted as modifying the request, and
 * every parameter a request is handed to with it. What reads or writes the body (getInputStream, getReader, getWriter,
 * getOutputStream), what may create state (getSession, getParts, getAsyncContext) and every setter, add*, send* and
 * reset keep the modifying default. Generated from the jar with javap; names types in full and imports none.
 */
public class JavaxServletHttp {
    public static final String PACKAGE_NAME = "javax.servlet.http";

    //public interface javax.servlet.http.HttpServletRequest
    class HttpServletRequest$ {
        @NotModified java.lang.String getAuthType() { return null; }
        @NotModified javax.servlet.http.Cookie[] getCookies() { return null; }
        @NotModified long getDateHeader(java.lang.String p0) { return 0; }
        @NotModified java.lang.String getHeader(java.lang.String p0) { return null; }
        @NotModified java.util.Enumeration<java.lang.String> getHeaders(java.lang.String p0) { return null; }
        @NotModified java.util.Enumeration<java.lang.String> getHeaderNames() { return null; }
        @NotModified int getIntHeader(java.lang.String p0) { return 0; }
        @NotModified javax.servlet.http.HttpServletMapping getHttpServletMapping() { return null; }
        @NotModified java.lang.String getMethod() { return null; }
        @NotModified java.lang.String getPathInfo() { return null; }
        @NotModified java.lang.String getPathTranslated() { return null; }
        @NotModified java.lang.String getContextPath() { return null; }
        @NotModified java.lang.String getQueryString() { return null; }
        @NotModified java.lang.String getRemoteUser() { return null; }
        @NotModified boolean isUserInRole(java.lang.String p0) { return false; }
        @NotModified java.security.Principal getUserPrincipal() { return null; }
        @NotModified java.lang.String getRequestedSessionId() { return null; }
        @NotModified java.lang.String getRequestURI() { return null; }
        @NotModified java.lang.StringBuffer getRequestURL() { return null; }
        @NotModified java.lang.String getServletPath() { return null; }
        @NotModified boolean isRequestedSessionIdValid() { return false; }
        @NotModified boolean isRequestedSessionIdFromCookie() { return false; }
        @NotModified boolean isRequestedSessionIdFromURL() { return false; }
        @NotModified boolean isRequestedSessionIdFromUrl() { return false; }
    }

    //public interface javax.servlet.http.HttpServletResponse
    class HttpServletResponse$ {
        @NotModified boolean containsHeader(java.lang.String p0) { return false; }
        @NotModified java.lang.String encodeURL(java.lang.String p0) { return null; }
        @NotModified java.lang.String encodeRedirectURL(java.lang.String p0) { return null; }
        @NotModified java.lang.String encodeUrl(java.lang.String p0) { return null; }
        @NotModified java.lang.String encodeRedirectUrl(java.lang.String p0) { return null; }
        @NotModified int getStatus() { return 0; }
        @NotModified java.lang.String getHeader(java.lang.String p0) { return null; }
        @NotModified java.util.Collection<java.lang.String> getHeaders(java.lang.String p0) { return null; }
        @NotModified java.util.Collection<java.lang.String> getHeaderNames() { return null; }
    }
}
