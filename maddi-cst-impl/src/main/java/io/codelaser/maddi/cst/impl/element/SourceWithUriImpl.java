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

package io.codelaser.maddi.cst.impl.element;

import java.net.URI;

import io.codelaser.maddi.cst.api.element.DetailedSources;
import io.codelaser.maddi.cst.api.element.Source;

/**
 * A source declared in a file other than its compilation unit's (see {@link Source#uri()}): the members of a C# partial
 * type. A class of its own, so that the URI costs nothing on the millions of sources that have none.
 */
public class SourceWithUriImpl extends SourceImpl {
    private final URI uri;

    public SourceWithUriImpl(String index, int beginLine, int beginPos, int endLine, int endPos,
                             DetailedSources detailedSources, URI uri) {
        super(index, beginLine, beginPos, endLine, endPos, detailedSources);
        this.uri = uri;
    }

    @Override
    public URI uri() {
        return uri;
    }

    @Override
    public Source withUri(URI uri) {
        if (uri == null) return new SourceImpl(index(), beginLine(), beginPos(), endLine(), endPos(), detailedSources());
        return uri.equals(this.uri) ? this
                : new SourceWithUriImpl(index(), beginLine(), beginPos(), endLine(), endPos(), detailedSources(), uri);
    }

    @Override
    protected Source copy(String index, int beginLine, int beginPos, int endLine, int endPos,
                          DetailedSources detailedSources) {
        return new SourceWithUriImpl(index, beginLine, beginPos, endLine, endPos, detailedSources, uri);
    }

    @Override
    public String toString() {
        return isNoSource() ? super.toString() : super.toString() + "@" + uri;
    }
}
