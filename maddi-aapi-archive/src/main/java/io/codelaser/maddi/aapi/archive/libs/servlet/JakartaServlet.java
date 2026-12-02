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
 * The jakarta (6.0.0) servlet API, side-loaded (libs/servlet, SERVLET.md; CodeLaser/maddi-mod#56). The request's and the
 * response's getters read: without hints {@code request.getParameter("id")} counted as modifying the request, and
 * every parameter a request is handed to with it. What reads or writes the body (getInputStream, getReader, getWriter,
 * getOutputStream), what may create state (getSession, getParts, getAsyncContext) and every setter, add*, send* and
 * reset keep the modifying default. Generated from the jar with javap; names types in full and imports none.
 */
public class JakartaServlet {
    public static final String PACKAGE_NAME = "jakarta.servlet";

    //public interface jakarta.servlet.ServletRequest
    class ServletRequest$ {
        @NotModified java.lang.Object getAttribute(java.lang.String p0) { return null; }
        @NotModified java.util.Enumeration<java.lang.String> getAttributeNames() { return null; }
        @NotModified java.lang.String getCharacterEncoding() { return null; }
        @NotModified int getContentLength() { return 0; }
        @NotModified long getContentLengthLong() { return 0; }
        @NotModified java.lang.String getContentType() { return null; }
        @NotModified java.lang.String getParameter(java.lang.String p0) { return null; }
        @NotModified java.util.Enumeration<java.lang.String> getParameterNames() { return null; }
        @NotModified java.lang.String[] getParameterValues(java.lang.String p0) { return null; }
        @NotModified java.util.Map<java.lang.String, java.lang.String[]> getParameterMap() { return null; }
        @NotModified java.lang.String getProtocol() { return null; }
        @NotModified java.lang.String getScheme() { return null; }
        @NotModified java.lang.String getServerName() { return null; }
        @NotModified int getServerPort() { return 0; }
        @NotModified java.lang.String getRemoteAddr() { return null; }
        @NotModified java.lang.String getRemoteHost() { return null; }
        @NotModified java.util.Locale getLocale() { return null; }
        @NotModified java.util.Enumeration<java.util.Locale> getLocales() { return null; }
        @NotModified boolean isSecure() { return false; }
        @NotModified int getRemotePort() { return 0; }
        @NotModified java.lang.String getLocalName() { return null; }
        @NotModified java.lang.String getLocalAddr() { return null; }
        @NotModified int getLocalPort() { return 0; }
        @NotModified jakarta.servlet.ServletContext getServletContext() { return null; }
        @NotModified boolean isAsyncStarted() { return false; }
        @NotModified boolean isAsyncSupported() { return false; }
        @NotModified jakarta.servlet.DispatcherType getDispatcherType() { return null; }
        @NotModified java.lang.String getRequestId() { return null; }
        @NotModified java.lang.String getProtocolRequestId() { return null; }
        @NotModified jakarta.servlet.ServletConnection getServletConnection() { return null; }
    }

    //public interface jakarta.servlet.ServletResponse
    class ServletResponse$ {
        @NotModified java.lang.String getCharacterEncoding() { return null; }
        @NotModified java.lang.String getContentType() { return null; }
        @NotModified int getBufferSize() { return 0; }
        @NotModified boolean isCommitted() { return false; }
        @NotModified java.util.Locale getLocale() { return null; }
    }
}
