package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.channels.SocketChannel;
import java.util.*;
import java.util.concurrent.ConcurrentMap;
import javax.servlet.RequestDispatcher;
import javax.servlet.Servlet;
import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.eclipse.jetty.http.MimeTypes;
import org.eclipse.jetty.io.Buffer;
import org.eclipse.jetty.io.Connection;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.io.nio.SelectChannelEndPoint;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.server.handler.ConnectHandler;
import org.eclipse.jetty.server.handler.ContextHandler;
import org.eclipse.jetty.server.handler.ErrorHandler;
import org.eclipse.jetty.util.Attributes;
import org.eclipse.jetty.util.log.Logger;
import org.eclipse.jetty.util.resource.Resource;
import org.eclipse.jetty.util.thread.ThreadPool;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.IgnoreModifications;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgEclipseJettyServerHandler {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.handler";
    //public abstract class AbstractHandler extends AggregateLifeCycle implements Handler
    @Independent(absent = true)
    class AbstractHandler$ {
        AbstractHandler$() { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Destroyable
        @Modified
        void destroy() { }

        //override from org.eclipse.jetty.util.component.AggregateLifeCycle
        @NotModified
        void dumpThis(@Independent @Modified Appendable out) { }

        //override from org.eclipse.jetty.server.Handler
        @Independent(absent = true) @NotModified @GetSet("_server")
        Server getServer() { return null; }

        //override from org.eclipse.jetty.server.Handler
        @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
    }

    //public abstract class AbstractHandlerContainer extends AbstractHandler implements HandlerContainer
    @Independent(absent = true)
    class AbstractHandlerContainer$ {
        AbstractHandlerContainer$() { }
        //override from org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Dumpable
        @NotModified
        void dump(@Independent @Modified Appendable out, String indent) { }

        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent @NotModified
        <T extends Handler> T getChildHandlerByClass(Class<T> byclass) { return null; }

        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent @NotModified
        Handler[] getChildHandlers() { return null; }

        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent @NotModified
        Handler[] getChildHandlersByClass(Class<?> byclass) { return null; }
    }

    //public class ConnectHandler extends HandlerWrapper
    @Independent(absent = true)
    class ConnectHandler$ {
        //public class ClientToProxyConnection implements Connection
        @Independent(absent = true)
        class ClientToProxyConnection {
            ClientToProxyConnection(
                @Independent(absent = true) @NotModified ConcurrentMap<String, Object> context,
                @Independent(absent = true) @Modified SocketChannel channel,
                @Independent(absent = true) @Modified EndPoint endPoint,
                long timestamp) { }
            @StaticSideEffects @Modified void close() { }
            @Modified void closeClient() { }
            @StaticSideEffects @Modified void closeServer() { }
            //override from org.eclipse.jetty.io.Connection
            @NotModified
            void closed() { }

            //override from org.eclipse.jetty.io.Connection
            @NotModified @GetSet("_timestamp")
            long getTimeStamp() { return 0L; }

            //override from org.eclipse.jetty.io.Connection
            @Fluent @StaticSideEffects @Independent @Modified
            Connection handle() { return null; }

            //override from org.eclipse.jetty.io.Connection
            @NotModified
            boolean isIdle() { return false; }

            //override from org.eclipse.jetty.io.Connection
            @NotModified
            boolean isSuspended() { return false; }

            @Modified @GetSet("_toServer")
            void setConnection(@Independent(absent = true) @Modified ConnectHandler.ProxyToServerConnection connection) { }

            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
        }

        //public class ProxyToServerConnection implements Connection
        @Independent(absent = true)
        class ProxyToServerConnection {
            ProxyToServerConnection(
                @Independent(absent = true) @NotModified ConcurrentMap<String, Object> context,
                @Independent(absent = true) @Modified Buffer data) { }
            @StaticSideEffects @Modified void close() { }
            @Modified void closeClient() { }
            @StaticSideEffects @Modified void closeServer() { }
            //override from org.eclipse.jetty.io.Connection
            @NotModified
            void closed() { }

            //override from org.eclipse.jetty.io.Connection
            @NotModified @GetSet("_timestamp")
            long getTimeStamp() { return 0L; }

            //override from org.eclipse.jetty.io.Connection
            @Fluent @StaticSideEffects @Independent @Modified
            Connection handle() { return null; }

            //override from org.eclipse.jetty.io.Connection
            @NotModified
            boolean isIdle() { return false; }

            //override from org.eclipse.jetty.io.Connection
            @NotModified
            boolean isSuspended() { return false; }
            @Modified void ready() { }
            @Modified @GetSet("_toClient")
            void setConnection(@Independent(absent = true) @Modified ConnectHandler.ClientToProxyConnection connection) { }

            @Modified @GetSet("_endPoint")
            void setEndPoint(@Independent(absent = true) @Modified SelectChannelEndPoint endpoint) { }
            @Modified @GetSet("_timestamp") void setTimeStamp(long timestamp) { }
            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
            @Modified void waitReady(long timeout) { }
        }
        @StaticSideEffects ConnectHandler$() { }
        @StaticSideEffects
        ConnectHandler$(@Independent @NotModified String[] white, @Independent @NotModified String[] black) { }
        @StaticSideEffects ConnectHandler$(@Independent(absent = true) @Modified Handler handler) { }
        @StaticSideEffects
        ConnectHandler$(
            @Independent(absent = true) @Modified Handler handler,
            @Independent @NotModified String[] white,
            @Independent @NotModified String[] black) { }
        @Modified void addBlack(String entry) { }
        @Modified void addWhite(String entry) { }
        //override from org.eclipse.jetty.server.handler.AbstractHandlerContainer, org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Dumpable
        @NotModified
        void dump(@Independent @Modified Appendable out, String indent) { }
        @NotModified @GetSet("_connectTimeout") int getConnectTimeout() { return 0; }
        @Independent(absent = true) @NotModified @GetSet("_threadPool") ThreadPool getThreadPool() { return null; }
        @NotModified @GetSet("_writeTimeout") int getWriteTimeout() { return 0; }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @Modified void setBlack(@Independent @NotModified String[] entries) { }
        @Modified @GetSet("_connectTimeout") void setConnectTimeout(int connectTimeout) { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }

        @StaticSideEffects @Modified
        void setThreadPool(@Independent(absent = true) @Modified ThreadPool threadPool) { }
        @Modified void setWhite(@Independent @NotModified String[] entries) { }
        @Modified @GetSet("_writeTimeout") void setWriteTimeout(int writeTimeout) { }
        @Modified boolean validateDestination(String host) { return false; }
    }

    //public class ContextHandler extends ScopedHandler implements Attributes, Server.Graceful
    @Independent(absent = true)
    class ContextHandler$ {
        static final String MANAGED_ATTRIBUTES = null;
        //public class Context implements ServletContext
        @FinalFields
        @Container
        @Independent
        class Context {
            //override from javax.servlet.ServletContext
            @UnmodifiableView @Independent(hc = true) @NotModified
            Object getAttribute(String name) { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            Enumeration getAttributeNames() { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            ServletContext getContext(String uripath) { return null; }
            @Independent @NotModified ContextHandler getContextHandler() { return null; }
            //override from javax.servlet.ServletContext
            @UnmodifiableView @NotModified
            String getContextPath() { return null; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @NotModified
            String getInitParameter(String name) { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            Enumeration getInitParameterNames() { return null; }

            //override from javax.servlet.ServletContext
            @NotModified
            int getMajorVersion() { return 0; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @NotModified
            String getMimeType(String file) { return null; }

            //override from javax.servlet.ServletContext
            @NotModified
            int getMinorVersion() { return 0; }

            //override from javax.servlet.ServletContext
            @Independent(absent = true) @NotModified
            RequestDispatcher getNamedDispatcher(String name) { return null; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @StaticSideEffects @NotModified
            String getRealPath(String path) { return null; }

            //override from javax.servlet.ServletContext
            @StaticSideEffects @Independent @NotModified
            RequestDispatcher getRequestDispatcher(String uriInContext) { return null; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @StaticSideEffects @Independent @NotModified
            URL getResource(String path) { return null; }

            //override from javax.servlet.ServletContext
            @StaticSideEffects @Independent @NotModified
            InputStream getResourceAsStream(String path) { return null; }

            //override from javax.servlet.ServletContext
            @StaticSideEffects @Independent @NotModified
            Set getResourcePaths(String path) { return null; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @NotModified
            String getServerInfo() { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            Servlet getServlet(String name) { return null; }

            //override from javax.servlet.ServletContext
            @UnmodifiableView @NotModified
            String getServletContextName() { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            Enumeration getServletNames() { return null; }

            //override from javax.servlet.ServletContext
            @Independent @NotModified
            Enumeration getServlets() { return null; }

            //override from javax.servlet.ServletContext
            @Modified
            void log(@Independent @NotModified Exception exception, String msg) { }

            //override from javax.servlet.ServletContext
            @Modified
            void log(String msg) { }

            //override from javax.servlet.ServletContext
            @Modified
            void log(String message, @Independent @NotModified Throwable throwable) { }

            //override from javax.servlet.ServletContext
            @StaticSideEffects @Modified
            void removeAttribute(String name) { }

            //override from javax.servlet.ServletContext
            @StaticSideEffects @Modified
            void setAttribute(String name, @Independent(hc = true) @NotModified Object value) { }

            //override from javax.servlet.ServletContext
            @Modified
            boolean setInitParameter(String name, String value) { return false; }

            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
        }
        ContextHandler$() { }
        ContextHandler$(String contextPath) { }
        @StaticSideEffects
        ContextHandler$(@Independent(absent = true) @Modified HandlerContainer parent, String contextPath) { }
        @Modified void addEventListener(@Independent(absent = true) @NotModified EventListener listener) { }
        @Modified void addLocaleEncoding(String locale, String encoding) { }
        @StaticSideEffects @NotModified
        boolean checkContext(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletResponse response) { return false; }

        @StaticSideEffects @Modified
        void checkManagedAttribute(String name, @Independent(hc = true) @NotModified Object value) { }

        //override from org.eclipse.jetty.util.Attributes
        @StaticSideEffects @Modified
        void clearAttributes() { }

        //override from org.eclipse.jetty.server.handler.ScopedHandler
        @StaticSideEffects @Modified

        void doHandle(
            String target,
            @Independent(hc = true) @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        //override from org.eclipse.jetty.server.handler.ScopedHandler
        @StaticSideEffects @Modified

        void doScope(
            String target,
            @Independent(absent = true) @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        //override from org.eclipse.jetty.server.handler.AbstractHandlerContainer, org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Dumpable
        @NotModified
        void dump(@Independent @Modified Appendable out, String indent) { }
        @NotModified @GetSet("_allowNullPathInfo") boolean getAllowNullPathInfo() { return false; }
        //override from org.eclipse.jetty.util.Attributes
        @UnmodifiableView @Independent(hc = true) @NotModified
        Object getAttribute(String name) { return null; }

        //override from org.eclipse.jetty.util.Attributes
        @Independent(hc = true) @NotModified
        Enumeration getAttributeNames() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_attributes") Attributes getAttributes() { return null; }
        @Independent(absent = true) @NotModified Resource getBaseResource() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_classLoader") ClassLoader getClassLoader() { return null; }
        @UnmodifiableView @StaticSideEffects @NotModified String getClassPath() { return null; }
        @Independent @NotModified String[] getConnectorNames() { return null; }
        @NotModified @GetSet("_contextPath") String getContextPath() { return null; }
        @Independent(absent = true) @NotModified static ContextHandler.Context getCurrentContext() { return null; }
        @NotModified @GetSet("_displayName") String getDisplayName() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_errorHandler")
        ErrorHandler getErrorHandler() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_eventListeners")
        EventListener[] getEventListeners() { return null; }
        @UnmodifiableView @NotModified String getInitParameter(String name) { return null; }
        @Independent @NotModified Enumeration getInitParameterNames() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_initParams")
        Map<String, String> getInitParams() { return null; }
        @UnmodifiableView @NotModified String getLocaleEncoding(String locale) { return null; }
        @UnmodifiableView @NotModified
        String getLocaleEncoding(@Independent @NotModified Locale locale) { return null; }
        @Independent(absent = true) @NotModified @GetSet("_logger") Logger getLogger() { return null; }
        @NotModified @GetSet("_maxFormContentSize") int getMaxFormContentSize() { return 0; }
        @Independent(absent = true) @Modified MimeTypes getMimeTypes() { return null; }
        @StaticSideEffects @Independent(absent = true) @NotModified Resource getResource(String path) { return null; }
        @UnmodifiableView @NotModified String getResourceBase() { return null; }
        @StaticSideEffects @Independent @NotModified Set<String> getResourcePaths(String path) { return null; }
        @Independent(absent = true) @NotModified @GetSet("_scontext")
        ContextHandler.Context getServletContext() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_vhosts") String[] getVirtualHosts() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_welcomeFiles") String[] getWelcomeFiles() { return null; }
        @Modified void handle(@Independent @Modified Runnable runnable) { }
        @NotModified @GetSet("_aliases") boolean isAliases() { return false; }
        @NotModified @GetSet("_available") boolean isAvailable() { return false; }
        @NotModified @GetSet("_compactPath") boolean isCompactPath() { return false; }
        @NotModified boolean isShutdown() { return false; }
        @UnmodifiableView @NotModified Class<?> loadClass(String className) { return null; }
        @StaticSideEffects @Independent @NotModified Resource newResource(String urlOrPath) { return null; }
        @StaticSideEffects @Independent @NotModified
        Resource newResource(@Independent @NotModified URL url) { return null; }

        //override from org.eclipse.jetty.util.Attributes
        @StaticSideEffects @Modified
        void removeAttribute(String name) { }
        @Modified @GetSet("_aliases") void setAliases(boolean aliases) { }
        @Modified @GetSet("_allowNullPathInfo") void setAllowNullPathInfo(boolean allowNullPathInfo) { }
        //override from org.eclipse.jetty.util.Attributes
        @StaticSideEffects @Modified
        void setAttribute(String name, @Independent(hc = true) @NotModified Object value) { }

        @StaticSideEffects @Modified
        void setAttributes(@Independent(absent = true) @NotModified Attributes attributes) { }
        @Modified void setAvailable(boolean available) { }
        @Modified @GetSet("_baseResource")
        void setBaseResource(@Independent(absent = true) @Modified Resource base) { }

        @Modified @GetSet("_classLoader")
        void setClassLoader(@Independent(absent = true) @Modified ClassLoader classLoader) { }
        @Modified @GetSet("_compactPath") void setCompactPath(boolean compactPath) { }
        @Modified void setConnectorNames(@Independent @NotModified String[] connectors) { }
        @Modified void setContextPath(String contextPath) { }
        @Modified @GetSet("_displayName") void setDisplayName(String servletContextName) { }
        @StaticSideEffects @Modified
        void setErrorHandler(@Independent(absent = true) @Modified ErrorHandler errorHandler) { }
        @Modified void setEventListeners(@Independent(absent = true) @Modified EventListener[] eventListeners) { }
        @UnmodifiableView @Modified String setInitParameter(String name, String value) { return null; }
        @Modified @GetSet("_logger") void setLogger(@Independent(absent = true) @Modified Logger logger) { }
        @StaticSideEffects @Modified
        void setManagedAttribute(String name, @Independent(hc = true) @NotModified Object value) { }
        @Modified @GetSet("_maxFormContentSize") void setMaxFormContentSize(int maxSize) { }
        @Modified @GetSet("_mimeTypes")
        void setMimeTypes(@Independent(absent = true) @Modified MimeTypes mimeTypes) { }
        @StaticSideEffects @Modified void setResourceBase(String resourceBase) { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }

        //override from org.eclipse.jetty.server.Server.Graceful
        @Modified
        void setShutdown(boolean shutdown) { }
        @Modified void setVirtualHosts(@Independent(absent = true) @Modified String[] vhosts) { }
        @Modified @GetSet("_welcomeFiles")
        void setWelcomeFiles(@Independent(absent = true) @NotModified String[] files) { }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class ContextHandlerCollection extends HandlerCollection
    @Independent(absent = true)
    class ContextHandlerCollection$ {
        ContextHandlerCollection$() { }
        @StaticSideEffects @Independent(absent = true) @Modified
        ContextHandler addContext(String contextPath, String resourceBase) { return null; }
        @NotModified @GetSet("_contextClass") Class getContextClass() { return null; }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerCollection
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @Modified void mapContexts() { }
        @Modified void setContextClass(Class contextClass) { }
        //override from org.eclipse.jetty.server.handler.HandlerCollection
        @StaticSideEffects @Modified
        void setHandlers(@Independent(absent = true) @Modified Handler[] handlers) { }
    }

    //public class DebugHandler extends HandlerWrapper
    @Independent(absent = true)
    class DebugHandler$ {
        DebugHandler$() { }
        @Independent(absent = true) @NotModified @GetSet("_out") OutputStream getOutputStream() { return null; }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @Modified @GetSet("_out") void setOutputStream(@Independent(absent = true) @Modified OutputStream out) { }
    }

    //public class DefaultHandler extends AbstractHandler
    @Independent(absent = true)
    class DefaultHandler$ {
        @StaticSideEffects DefaultHandler$() { }
        @NotModified @GetSet("_serveIcon") boolean getServeIcon() { return false; }
        @NotModified @GetSet("_showContexts") boolean getShowContexts() { return false; }
        //override from org.eclipse.jetty.server.Handler
        @NotModified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @Modified @GetSet("_serveIcon") void setServeIcon(boolean serveIcon) { }
        @Modified @GetSet("_showContexts") void setShowContexts(boolean show) { }
    }

    //public class ErrorHandler extends AbstractHandler
    @Independent(absent = true)
    class ErrorHandler$ {
        ErrorHandler$() { }
        @NotModified @GetSet("_cacheControl") String getCacheControl() { return null; }
        //override from org.eclipse.jetty.server.Handler
        @Modified

        void handle(
            String target,
            @Independent @NotModified Request baseRequest,
            @Independent(absent = true) @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @NotModified @GetSet("_showStacks") boolean isShowStacks() { return false; }
        @Modified @GetSet("_cacheControl") void setCacheControl(String cacheControl) { }
        @Modified @GetSet("_showStacks") void setShowStacks(boolean showStacks) { }
    }

    //public class HandlerCollection extends AbstractHandlerContainer
    @Independent(absent = true)
    class HandlerCollection$ {
        HandlerCollection$() { }
        HandlerCollection$(boolean mutableWhenRunning) { }
        @StaticSideEffects @Modified void addHandler(@Independent(absent = true) @Modified Handler handler) { }
        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent(absent = true) @NotModified @GetSet("_handlers")
        Handler[] getHandlers() { return null; }

        //override from org.eclipse.jetty.server.Handler
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @NotModified @GetSet("_parallelStart") boolean isParallelStart() { return false; }
        @StaticSideEffects @Modified void removeHandler(@Independent @NotModified Handler handler) { }
        @StaticSideEffects @Modified void setHandlers(@Independent(absent = true) @Modified Handler[] handlers) { }
        @Modified @GetSet("_parallelStart") void setParallelStart(boolean parallelStart) { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
    }

    //public class HandlerList extends HandlerCollection
    @Independent(absent = true)
    class HandlerList$ {
        HandlerList$() { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerCollection
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
    }

    //public class HandlerWrapper extends AbstractHandlerContainer
    @Independent(absent = true)
    class HandlerWrapper$ {
        HandlerWrapper$() { }
        @Independent(absent = true) @NotModified @GetSet("_handler") Handler getHandler() { return null; }
        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent(absent = true) @NotModified
        Handler[] getHandlers() { return null; }
        @Independent @NotModified <H extends Handler> H getNestedHandlerByClass(Class<H> byclass) { return null; }
        //override from org.eclipse.jetty.server.Handler
        @Modified

        void handle(
            String target,
            @Independent(absent = true) @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @StaticSideEffects @Modified void setHandler(@Independent(absent = true) @Modified Handler handler) { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
    }

    //public class HotSwapHandler extends AbstractHandlerContainer
    @Independent(absent = true)
    class HotSwapHandler$ {
        HotSwapHandler$() { }
        @Independent(absent = true) @NotModified @GetSet("_handler") Handler getHandler() { return null; }
        //override from org.eclipse.jetty.server.HandlerContainer
        @Independent(absent = true) @NotModified
        Handler[] getHandlers() { return null; }

        //override from org.eclipse.jetty.server.Handler
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @StaticSideEffects @Modified void setHandler(@Independent(absent = true) @Modified Handler handler) { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
    }

    //public class IPAccessHandler extends HandlerWrapper
    @Independent(absent = true)
    class IPAccessHandler$ {
        IPAccessHandler$() { }
        @StaticSideEffects
        IPAccessHandler$(@Independent @NotModified String[] white, @Independent @NotModified String[] black) { }
        @StaticSideEffects @Modified void addBlack(String entry) { }
        @StaticSideEffects @Modified void addWhite(String entry) { }
        //override from org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Dumpable
        @UnmodifiableView @NotModified
        String dump() { return null; }

        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
        @StaticSideEffects @Modified void setBlack(@Independent @NotModified String[] entries) { }
        @StaticSideEffects @Modified void setWhite(@Independent @NotModified String[] entries) { }
    }

    //public class MovedContextHandler extends ContextHandler
    @Container
    @Independent(absent = true)
    class MovedContextHandler$ {
        @StaticSideEffects MovedContextHandler$() { }
        @StaticSideEffects
        MovedContextHandler$(
            @Independent @NotModified HandlerContainer parent,
            String contextPath,
            String newContextURL) { }
        @NotModified @GetSet("_expires") String getExpires() { return null; }
        @NotModified @GetSet("_newContextURL") String getNewContextURL() { return null; }
        @NotModified @GetSet("_discardPathInfo") boolean isDiscardPathInfo() { return false; }
        @NotModified @GetSet("_discardQuery") boolean isDiscardQuery() { return false; }
        @NotModified @GetSet("_permanent") boolean isPermanent() { return false; }
        @Modified @GetSet("_discardPathInfo") void setDiscardPathInfo(boolean discardPathInfo) { }
        @Modified @GetSet("_discardQuery") void setDiscardQuery(boolean discardQuery) { }
        @Modified @GetSet("_expires") void setExpires(String expires) { }
        @Modified @GetSet("_newContextURL") void setNewContextURL(String newContextURL) { }
        @Modified @GetSet("_permanent") void setPermanent(boolean permanent) { }
    }

    //public class ProxyHandler extends ConnectHandler
    @Container
    @Independent(absent = true)
    class ProxyHandler$ {
        @StaticSideEffects ProxyHandler$() { }
        @StaticSideEffects
        ProxyHandler$(@Independent @NotModified String[] white, @Independent @NotModified String[] black) { }
        @StaticSideEffects ProxyHandler$(@Independent(absent = true) @NotModified Handler handler) { }
        @StaticSideEffects
        ProxyHandler$(
            @Independent(absent = true) @NotModified Handler handler,
            @Independent @NotModified String[] white,
            @Independent @NotModified String[] black) { }
    }

    //public class RequestLogHandler extends HandlerWrapper
    @Independent(absent = true)
    class RequestLogHandler$ {
        RequestLogHandler$() { }
        @Independent(absent = true) @NotModified @GetSet("_requestLog") RequestLog getRequestLog() { return null; }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        @StaticSideEffects @Modified
        void setRequestLog(@Independent(absent = true) @Modified RequestLog requestLog) { }

        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
    }

    //public class ResourceHandler extends AbstractHandler
    @Independent(absent = true)
    class ResourceHandler$ {
        ResourceHandler$() { }
        //override from org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.util.component.AbstractLifeCycle, org.eclipse.jetty.util.component.AggregateLifeCycle
        @StaticSideEffects @Modified
        void doStart() { }
        @Independent(absent = true) @NotModified Resource getBaseResource() { return null; }
        @UnmodifiableView @Modified String getCacheControl() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_mimeTypes") MimeTypes getMimeTypes() { return null; }
        @StaticSideEffects @Independent @NotModified Resource getResource(String path) { return null; }
        @UnmodifiableView @NotModified String getResourceBase() { return null; }
        @StaticSideEffects @Independent(absent = true) @Modified Resource getStylesheet() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_welcomeFiles") String[] getWelcomeFiles() { return null; }
        //override from org.eclipse.jetty.server.Handler
        @StaticSideEffects @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent(absent = true) @Modified HttpServletResponse response) { }
        @NotModified @GetSet("_aliases") boolean isAliases() { return false; }
        @NotModified @GetSet("_directory") boolean isDirectoriesListed() { return false; }
        @Modified @GetSet("_aliases") void setAliases(boolean aliases) { }
        @Modified @GetSet("_baseResource")
        void setBaseResource(@Independent(absent = true) @Modified Resource base) { }
        @StaticSideEffects @Modified void setCacheControl(String cacheControl) { }
        @Modified @GetSet("_directory") void setDirectoriesListed(boolean directory) { }
        @Modified @GetSet("_mimeTypes")
        void setMimeTypes(@Independent(absent = true) @NotModified MimeTypes mimeTypes) { }
        @StaticSideEffects @Modified void setResourceBase(String resourceBase) { }
        @StaticSideEffects @Modified void setStylesheet(String stylesheet) { }
        @Modified @GetSet("_welcomeFiles")
        void setWelcomeFiles(@Independent(absent = true) @NotModified String[] welcomeFiles) { }
    }

    //public abstract class ScopedHandler extends HandlerWrapper
    @Independent(absent = true)
    class ScopedHandler$ {
        ScopedHandler$() { }
        @Modified
        void doHandle(
            String arg0,
            @Independent(hc = true) @Modified Request arg1,
            @Independent @Modified HttpServletRequest arg2,
            @Independent @Modified HttpServletResponse arg3) { }

        @Modified
        void doScope(
            String arg0,
            @Independent(absent = true) @Modified Request arg1,
            @Independent @Modified HttpServletRequest arg2,
            @Independent @Modified HttpServletResponse arg3) { }

        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @Modified

        void handle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        @Modified
        void nextHandle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        @Modified
        void nextScope(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }
    }

    //public class StatisticsHandler extends HandlerWrapper
    @Independent(absent = true)
    class StatisticsHandler$ {
        StatisticsHandler$() { }
        @NotModified int getDispatched() { return 0; }
        @NotModified int getDispatchedActive() { return 0; }
        @NotModified int getDispatchedActiveMax() { return 0; }
        @NotModified long getDispatchedTimeMax() { return 0L; }
        @NotModified double getDispatchedTimeMean() { return 0.0; }
        @NotModified double getDispatchedTimeStdDev() { return 0.0; }
        @NotModified long getDispatchedTimeTotal() { return 0L; }
        @NotModified int getExpires() { return 0; }
        @NotModified long getRequestTimeMax() { return 0L; }
        @NotModified double getRequestTimeMean() { return 0.0; }
        @NotModified double getRequestTimeStdDev() { return 0.0; }
        @NotModified long getRequestTimeTotal() { return 0L; }
        @NotModified int getRequests() { return 0; }
        @NotModified int getRequestsActive() { return 0; }
        @NotModified int getRequestsActiveMax() { return 0; }
        @NotModified int getResponses1xx() { return 0; }
        @NotModified int getResponses2xx() { return 0; }
        @NotModified int getResponses3xx() { return 0; }
        @NotModified int getResponses4xx() { return 0; }
        @NotModified int getResponses5xx() { return 0; }
        @NotModified long getResponsesBytesTotal() { return 0L; }
        @NotModified int getResumes() { return 0; }
        @NotModified long getStatsOnMs() { return 0L; }
        @NotModified int getSuspends() { return 0; }
        @NotModified int getSuspendsActive() { return 0; }
        @NotModified int getSuspendsActiveMax() { return 0; }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.HandlerWrapper
        @Modified

        void handle(
            String path,
            @Independent(absent = true) @Modified Request request,
            @Independent @Modified HttpServletRequest httpRequest,
            @Independent @Modified HttpServletResponse httpResponse) { }
        @Modified void statsReset() { }
        @UnmodifiableView @NotModified String toStatsHTML() { return null; }
    }
}
