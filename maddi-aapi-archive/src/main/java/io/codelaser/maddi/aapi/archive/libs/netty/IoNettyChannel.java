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

package io.codelaser.maddi.aapi.archive.libs.netty;

import io.codelaser.maddi.annotation.NotModified;

/**
 * netty-transport (4.1.53.Final), side-loaded (libs/netty, NETTY.md; CodeLaser/maddi-mod#56). ChannelHandlerContext's
 * getters read. The fire*, write*, read and flush methods act on the pipeline: they keep the modifying default.
 */
public class IoNettyChannel {
    public static final String PACKAGE_NAME = "io.netty.channel";

    //public interface io.netty.channel.ChannelHandlerContext
    class ChannelHandlerContext$ {
        @NotModified io.netty.channel.Channel channel() { return null; }
        @NotModified io.netty.util.concurrent.EventExecutor executor() { return null; }
        @NotModified java.lang.String name() { return null; }
        @NotModified io.netty.channel.ChannelHandler handler() { return null; }
        @NotModified boolean isRemoved() { return false; }
        @NotModified io.netty.channel.ChannelPipeline pipeline() { return null; }
        @NotModified io.netty.buffer.ByteBufAllocator alloc() { return null; }
    }
}
