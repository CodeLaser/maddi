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

package io.codelaser.maddi.inspection.resource;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Pattern;

/**
 * From a path, as a build tool, an IDE or a user writes it, to the {@code file:} URI that identifies a source set or a
 * class-path part. The one place that does so: the paths come from other systems, so none of this depends on the
 * system it runs on.
 */
public final class PathUri {

    private static final Pattern WINDOWS_DRIVE = Pattern.compile("[A-Za-z]:[\\\\/]");
    private static final Pattern SCHEME = Pattern.compile("[A-Za-z-]+:.+");

    private PathUri() {
    }

    /**
     * {@code file:} + path, where characters that mean something else in a URI, or that it may not hold, are
     * percent-encoded: a space, {@code #}, {@code ?}, {@code %}. So {@code getPath()} and {@code Path.of(uri)} give the
     * path back. {@code C:\x} becomes {@code file:/C:/x}. A relative path stays relative, in an opaque URI.
     * <p>
     * Not {@code Path.toUri()}: it adds {@code //} and, for an existing directory, a trailing slash, makes a relative
     * path absolute, and these URIs are compared with each other.
     */
    public static URI ofPath(String path) {
        String slashed = isWindowsAbsolute(path) ? "/" + path.replace('\\', '/') : path;
        try {
            return slashed.startsWith("/") ? new URI("file", null, slashed, null) : new URI("file", slashed, null);
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("Cannot make a file URI of " + path, e);
        }
    }

    /** As {@link #ofPath}, unless it is a URI already, such as {@code jmod:java.base}. A drive is not a scheme. */
    public static URI ofPathOrUri(String pathOrUri) {
        return !isWindowsAbsolute(pathOrUri) && SCHEME.matcher(pathOrUri).matches()
                ? URI.create(pathOrUri) : ofPath(pathOrUri);
    }

    /** The last part of a path; a {@code \} separates in a Windows path only, elsewhere it may be part of a name. */
    public static String fileName(String path) {
        int slash = path.lastIndexOf('/');
        return path.substring(1 + (isWindowsAbsolute(path) ? Math.max(slash, path.lastIndexOf('\\')) : slash));
    }

    private static boolean isWindowsAbsolute(String path) {
        return WINDOWS_DRIVE.matcher(path).lookingAt();
    }
}
