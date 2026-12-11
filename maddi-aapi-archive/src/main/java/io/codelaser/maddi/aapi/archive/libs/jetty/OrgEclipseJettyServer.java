package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.security.Principal;
import java.util.*;
import javax.security.auth.Subject;
import javax.servlet.RequestDispatcher;
import javax.servlet.ServletContext;
import javax.servlet.ServletInputStream;
import javax.servlet.ServletOutputStream;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.*;
import org.eclipse.jetty.continuation.ContinuationListener;
import org.eclipse.jetty.http.*;
import org.eclipse.jetty.io.*;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.server.handler.ContextHandler;
import org.eclipse.jetty.server.session.SessionHandler;
import org.eclipse.jetty.util.Attributes;
import org.eclipse.jetty.util.MultiMap;
import org.eclipse.jetty.util.component.Container;
import org.eclipse.jetty.util.component.LifeCycle;
import org.eclipse.jetty.util.resource.Resource;
import org.eclipse.jetty.util.resource.ResourceFactory;
import org.eclipse.jetty.util.thread.ThreadPool;
import org.eclipse.jetty.util.thread.Timeout;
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
public class OrgEclipseJettyServer {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server";
    //public abstract class AbstractConnector extends HttpBuffers implements Connector, Dumpable
    @Independent(absent = true)
    class AbstractConnector$ {
        AbstractConnector$() { }
        //override from org.eclipse.jetty.server.Connector
        @StaticSideEffects @Modified
        void customize(@Independent @Modified EndPoint endpoint, @Independent @Modified Request request) { }

        //override from org.eclipse.jetty.util.component.Dumpable
        @UnmodifiableView @StaticSideEffects @Modified
        String dump() { return null; }

        //override from org.eclipse.jetty.util.component.Dumpable
        @Modified
        void dump(@Independent @Modified Appendable out, String indent) { }
        @NotModified @GetSet("_acceptQueueSize") int getAcceptQueueSize() { return 0; }
        @NotModified @GetSet("_acceptorPriorityOffset") int getAcceptorPriorityOffset() { return 0; }
        @NotModified @GetSet("_acceptors") int getAcceptors() { return 0; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_confidentialPort")
        int getConfidentialPort() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_confidentialScheme")
        String getConfidentialScheme() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getConnections() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        long getConnectionsDurationMax() { return 0L; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        double getConnectionsDurationMean() { return 0.0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        double getConnectionsDurationStdDev() { return 0.0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        long getConnectionsDurationTotal() { return 0L; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getConnectionsOpen() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getConnectionsOpenMax() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getConnectionsRequestsMax() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        double getConnectionsRequestsMean() { return 0.0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        double getConnectionsRequestsStdDev() { return 0.0; }
        @NotModified @GetSet("_forwardedForHeader") String getForwardedForHeader() { return null; }
        @NotModified @GetSet("_forwardedHostHeader") String getForwardedHostHeader() { return null; }
        @NotModified @GetSet("_forwardedProtoHeader") String getForwardedProtoHeader() { return null; }
        @NotModified @GetSet("_forwardedServerHeader") String getForwardedServerHeader() { return null; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_host")
        String getHost() { return null; }
        @NotModified @GetSet("_hostHeader") String getHostHeader() { return null; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_integralPort")
        int getIntegralPort() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_integralScheme")
        String getIntegralScheme() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getLowResourceMaxIdleTime() { return 0; }
        @NotModified @GetSet("_lowResourceMaxIdleTime") int getLowResourcesMaxIdleTime() { return 0; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_maxIdleTime")
        int getMaxIdleTime() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @UnmodifiableView @Modified
        String getName() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_port")
        int getPort() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getRequests() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_useDNS")
        boolean getResolveNames() { return false; }
        @NotModified @GetSet("_reuseAddress") boolean getReuseAddress() { return false; }
        //override from org.eclipse.jetty.server.Connector
        @Independent(absent = true) @NotModified @GetSet("_server")
        Server getServer() { return null; }
        @NotModified @GetSet("_soLingerTime") int getSoLingerTime() { return 0; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified
        boolean getStatsOn() { return false; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        long getStatsOnMs() { return 0L; }
        @Independent(absent = true) @NotModified @GetSet("_threadPool") ThreadPool getThreadPool() { return null; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified
        boolean isConfidential(@Independent @Modified Request request) { return false; }
        @NotModified @GetSet("_forwarded") boolean isForwarded() { return false; }
        //override from org.eclipse.jetty.server.Connector
        @NotModified
        boolean isIntegral(@Independent @Modified Request request) { return false; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        boolean isLowResources() { return false; }
        @NotModified void join() { }
        //override from org.eclipse.jetty.http.HttpBuffers
        @Independent @NotModified
        Buffer newRequestBuffer(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers
        @Independent @NotModified
        Buffer newRequestHeader(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers
        @Independent @NotModified
        Buffer newResponseBuffer(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers
        @Independent @NotModified
        Buffer newResponseHeader(int size) { return null; }

        //override from org.eclipse.jetty.server.Connector
        @Modified
        void persist(@Independent @Modified EndPoint endpoint) { }
        @Modified @GetSet("_acceptQueueSize") void setAcceptQueueSize(int acceptQueueSize) { }
        @Modified @GetSet("_acceptorPriorityOffset") void setAcceptorPriorityOffset(int offset) { }
        @StaticSideEffects @Modified @GetSet("_acceptors") void setAcceptors(int acceptors) { }
        @Modified @GetSet("_confidentialPort") void setConfidentialPort(int confidentialPort) { }
        @Modified @GetSet("_confidentialScheme") void setConfidentialScheme(String confidentialScheme) { }
        @StaticSideEffects @Modified @GetSet("_forwarded") void setForwarded(boolean check) { }
        @Modified @GetSet("_forwardedForHeader") void setForwardedForHeader(String forwardedRemoteAddressHeader) { }
        @Modified @GetSet("_forwardedHostHeader") void setForwardedHostHeader(String forwardedHostHeader) { }
        @Modified @GetSet("_forwardedProtoHeader") void setForwardedProtoHeader(String forwardedProtoHeader) { }
        @Modified @GetSet("_forwardedServerHeader") void setForwardedServerHeader(String forwardedServerHeader) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified @GetSet("_host")
        void setHost(String host) { }
        @Modified @GetSet("_hostHeader") void setHostHeader(String hostHeader) { }
        @Modified @GetSet("_integralPort") void setIntegralPort(int integralPort) { }
        @Modified @GetSet("_integralScheme") void setIntegralScheme(String integralScheme) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified
        void setLowResourceMaxIdleTime(int maxIdleTime) { }
        @Modified @GetSet("_lowResourceMaxIdleTime") void setLowResourcesMaxIdleTime(int maxIdleTime) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified @GetSet("_maxIdleTime")
        void setMaxIdleTime(int maxIdleTime) { }
        @Modified @GetSet("_name") void setName(String name) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified @GetSet("_port")
        void setPort(int port) { }
        @Modified @GetSet("_useDNS") void setResolveNames(boolean resolve) { }
        @Modified @GetSet("_reuseAddress") void setReuseAddress(boolean reuseAddress) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified @GetSet("_server")
        void setServer(@Independent(absent = true) @Modified Server server) { }
        @Modified @GetSet("_soLingerTime") void setSoLingerTime(int soLingerTime) { }
        //override from org.eclipse.jetty.server.Connector
        @StaticSideEffects @Modified
        void setStatsOn(boolean on) { }
        @Modified @GetSet("_threadPool") void setThreadPool(@Independent(absent = true) @Modified ThreadPool pool) { }
        //override from org.eclipse.jetty.server.Connector
        @Modified
        void statsReset() { }
        @NotModified void stopAccept(int acceptorID) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public interface AsyncContext
    @FinalFields
    @Independent(absent = true)
    class AsyncContext$ {
        static final String ASYNC_CONTEXT_PATH = null;
        static final String ASYNC_PATH_INFO = null;
        static final String ASYNC_QUERY_STRING = null;
        static final String ASYNC_REQUEST_URI = null;
        static final String ASYNC_SERVLET_PATH = null;
        @Modified void addContinuationListener(@Independent(absent = true) @NotModified ContinuationListener arg0) { }
        @Modified void complete() { }
        @Modified void dispatch() { }
        @Modified void dispatch(String arg0) { }
        @Modified void dispatch(@Independent(absent = true) @Modified ServletContext arg0, String arg1) { }
        @Independent(absent = true) @NotModified ServletRequest getRequest() { return null; }
        @Independent(absent = true) @NotModified ServletResponse getResponse() { return null; }
        @NotModified boolean hasOriginalRequestAndResponse() { return false; }
        @Modified void setTimeout(long arg0) { }
        @Modified void start(@IgnoreModifications @Independent @Modified Runnable arg0) { }
    }

    //public class AsyncContinuation implements AsyncContext, Continuation
    @Independent(absent = true)
    class AsyncContinuation$ {
        //public class AsyncEventState extends Task implements Runnable
        @Independent(absent = true)
        class AsyncEventState {
            AsyncEventState(
                @Independent(absent = true) @Modified ServletContext context,
                @Independent(absent = true) @Modified ServletRequest request,
                @Independent(absent = true) @Modified ServletResponse response) { }

            //override from org.eclipse.jetty.util.thread.Timeout.Task
            @StaticSideEffects @Modified
            void expired() { }

            @Independent(absent = true) @NotModified @GetSet("_dispatchContext")
            ServletContext getDispatchContext() { return null; }
            @NotModified @GetSet("_path") String getPath() { return null; }
            @Independent(absent = true) @NotModified @GetSet("_request") ServletRequest getRequest() { return null; }
            @Independent(absent = true) @NotModified @GetSet("_response")
            ServletResponse getResponse() { return null; }
            @Independent(absent = true) @NotModified ServletContext getServletContext() { return null; }
            @Independent(absent = true) @NotModified @GetSet("_suspendedContext")
            ServletContext getSuspendedContext() { return null; }

            //override from java.lang.Runnable
            @StaticSideEffects @Modified
            void run() { }
        }

        //override from org.eclipse.jetty.continuation.Continuation, org.eclipse.jetty.server.AsyncContext
        @Modified
        void addContinuationListener(@Independent(absent = true) @NotModified ContinuationListener listener) { }
        @Modified void cancel() { }
        //override from org.eclipse.jetty.continuation.Continuation, org.eclipse.jetty.server.AsyncContext
        @Modified
        void complete() { }

        //override from org.eclipse.jetty.server.AsyncContext
        @Modified
        void dispatch() { }

        //override from org.eclipse.jetty.server.AsyncContext
        @Modified
        void dispatch(String path) { }

        //override from org.eclipse.jetty.server.AsyncContext
        @Modified
        void dispatch(@Independent(absent = true) @Modified ServletContext context, String path) { }

        @Independent(absent = true) @NotModified
        AsyncContinuation.AsyncEventState getAsyncEventState() { return null; }

        //override from org.eclipse.jetty.continuation.Continuation
        @UnmodifiableView @Independent(absent = true) @NotModified
        Object getAttribute(String name) { return null; }
        @Independent(absent = true) @NotModified Request getBaseRequest() { return null; }
        @Independent @NotModified ContextHandler getContextHandler() { return null; }
        //override from org.eclipse.jetty.server.AsyncContext
        @Independent(absent = true) @NotModified
        ServletRequest getRequest() { return null; }

        //override from org.eclipse.jetty.server.AsyncContext
        @Independent(absent = true) @NotModified
        ServletResponse getResponse() { return null; }

        //override from org.eclipse.jetty.continuation.Continuation
        @Independent(absent = true) @NotModified
        ServletResponse getServletResponse() { return null; }
        @UnmodifiableView @NotModified String getStatusString() { return null; }
        @NotModified long getTimeout() { return 0L; }
        //override from org.eclipse.jetty.server.AsyncContext
        @NotModified
        boolean hasOriginalRequestAndResponse() { return false; }
        @NotModified boolean isAsync() { return false; }
        @NotModified boolean isAsyncStarted() { return false; }
        @NotModified boolean isComplete() { return false; }
        @NotModified boolean isCompleting() { return false; }
        //override from org.eclipse.jetty.continuation.Continuation
        @NotModified
        boolean isExpired() { return false; }

        //override from org.eclipse.jetty.continuation.Continuation
        @NotModified
        boolean isInitial() { return false; }

        //override from org.eclipse.jetty.continuation.Continuation
        @NotModified @GetSet("_responseWrapped")
        boolean isResponseWrapped() { return false; }

        //override from org.eclipse.jetty.continuation.Continuation
        @NotModified
        boolean isResumed() { return false; }

        //override from org.eclipse.jetty.continuation.Continuation
        @NotModified
        boolean isSuspended() { return false; }

        //override from org.eclipse.jetty.continuation.Continuation
        @Modified
        void removeAttribute(String name) { }

        //override from org.eclipse.jetty.continuation.Continuation
        @Modified
        void resume() { }

        //override from org.eclipse.jetty.continuation.Continuation
        @StaticSideEffects @Modified
        void setAttribute(String name, @Independent @Modified Object attribute) { }

        //override from org.eclipse.jetty.continuation.Continuation, org.eclipse.jetty.server.AsyncContext
        @Modified
        void setTimeout(long ms) { }

        //override from org.eclipse.jetty.server.AsyncContext
        @Modified
        void start(@Independent @Modified Runnable run) { }

        //override from org.eclipse.jetty.continuation.Continuation
        @Modified
        void suspend() { }

        //override from org.eclipse.jetty.continuation.Continuation
        @Modified
        void suspend(@Independent @Modified ServletResponse response) { }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.eclipse.jetty.continuation.Continuation
        @StaticSideEffects @NotModified
        void undispatch() { }
    }

    //public interface Authentication
    @ImmutableContainer(hc = true)
    @Independent
    class Authentication$ {
        @Immutable(hc = true) @Independent static final Authentication NOT_CHECKED = null;
        @Immutable(hc = true) @Independent @NotModified static final Authentication SEND_CONTINUE = null;
        @Immutable(hc = true) @Independent static final Authentication SEND_FAILURE = null;
        @Immutable(hc = true) @Independent @NotModified static final Authentication SEND_SUCCESS = null;
        @Immutable(hc = true) @Independent @NotModified static final Authentication UNAUTHENTICATED = null;
        //interface Challenge implements Authentication.ResponseSent
        @ImmutableContainer(hc = true)
        @Independent
        class Challenge { }

        //interface Deferred implements Authentication
        @FinalFields
        @Independent(hc = true)
        class Deferred {
            @UnmodifiableView @Independent(hc = true) @Modified
            Authentication authenticate(@Independent @Modified ServletRequest arg0) { return null; }

            @UnmodifiableView @Independent(hc = true) @Modified
            Authentication authenticate(
                @Independent @Modified ServletRequest arg0,
                @Independent @Modified ServletResponse arg1) { return null; }
            @Independent @Modified Authentication login(String arg0, String arg1) { return null; }
        }

        //interface Failure implements Authentication.ResponseSent
        @ImmutableContainer(hc = true)
        @Independent
        class Failure { }

        //interface ResponseSent implements Authentication
        @ImmutableContainer(hc = true)
        @Independent
        class ResponseSent { }

        //interface SendSuccess implements Authentication.ResponseSent
        @ImmutableContainer(hc = true)
        @Independent
        class SendSuccess { }

        //interface User implements Authentication
        @FinalFields
        @io.codelaser.maddi.annotation.Container
        @Independent(absent = true)
        class User {
            @NotModified String getAuthMethod() { return null; }
            @Independent(absent = true) @NotModified UserIdentity getUserIdentity() { return null; }
            @NotModified
            boolean isUserInRole(@Independent @NotModified UserIdentity.Scope arg0, String arg1) { return false; }
            @Modified void logout() { }
        }

        //interface Wrapped implements Authentication
        @FinalFields
        @io.codelaser.maddi.annotation.Container
        @Independent
        class Wrapped {
            @Independent(absent = true) @Modified HttpServletRequest getHttpServletRequest() { return null; }
            @Independent(absent = true) @Modified HttpServletResponse getHttpServletResponse() { return null; }
        }
    }

    //public interface Connector implements LifeCycle
    @FinalFields
    @Independent
    class Connector$ {
        @Modified void close() { }
        @Modified void customize(@Independent @Modified EndPoint arg0, @Independent @Modified Request arg1) { }
        @NotModified int getConfidentialPort() { return 0; }
        @NotModified String getConfidentialScheme() { return null; }
        @Independent(absent = true) @NotModified Object getConnection() { return null; }
        @NotModified int getConnections() { return 0; }
        @NotModified long getConnectionsDurationMax() { return 0L; }
        @NotModified double getConnectionsDurationMean() { return 0.0; }
        @NotModified double getConnectionsDurationStdDev() { return 0.0; }
        @NotModified long getConnectionsDurationTotal() { return 0L; }
        @NotModified int getConnectionsOpen() { return 0; }
        @NotModified int getConnectionsOpenMax() { return 0; }
        @NotModified int getConnectionsRequestsMax() { return 0; }
        @NotModified double getConnectionsRequestsMean() { return 0.0; }
        @NotModified double getConnectionsRequestsStdDev() { return 0.0; }
        @NotModified String getHost() { return null; }
        @NotModified int getIntegralPort() { return 0; }
        @NotModified String getIntegralScheme() { return null; }
        @NotModified int getLocalPort() { return 0; }
        @NotModified int getLowResourceMaxIdleTime() { return 0; }
        @NotModified int getMaxIdleTime() { return 0; }
        @UnmodifiableView @Modified String getName() { return null; }
        @NotModified int getPort() { return 0; }
        @NotModified int getRequestBufferSize() { return 0; }
        @Independent(absent = true) @NotModified Buffers getRequestBuffers() { return null; }
        @NotModified int getRequestHeaderSize() { return 0; }
        @NotModified int getRequests() { return 0; }
        @NotModified boolean getResolveNames() { return false; }
        @NotModified int getResponseBufferSize() { return 0; }
        @Independent(absent = true) @NotModified Buffers getResponseBuffers() { return null; }
        @NotModified int getResponseHeaderSize() { return 0; }
        @Independent(absent = true) @NotModified Server getServer() { return null; }
        @NotModified boolean getStatsOn() { return false; }
        @NotModified long getStatsOnMs() { return 0L; }
        @NotModified boolean isConfidential(@Independent @Modified Request arg0) { return false; }
        @NotModified boolean isIntegral(@Independent @Modified Request arg0) { return false; }
        @NotModified boolean isLowResources() { return false; }
        @Modified void open() { }
        @Modified void persist(@Independent @Modified EndPoint arg0) { }
        @Modified void setHost(String arg0) { }
        @Modified void setLowResourceMaxIdleTime(int arg0) { }
        @Modified void setMaxIdleTime(int arg0) { }
        @Modified void setPort(int arg0) { }
        @Modified void setRequestBufferSize(int arg0) { }
        @Modified void setRequestHeaderSize(int arg0) { }
        @Modified void setResponseBufferSize(int arg0) { }
        @Modified void setResponseHeaderSize(int arg0) { }
        @Modified void setServer(@Independent(absent = true) @Modified Server arg0) { }
        @Modified void setStatsOn(boolean arg0) { }
        @Modified void statsReset() { }
    }

    //public class CookieCutter
    @Independent(absent = true)
    class CookieCutter$ {
        CookieCutter$() { }
        @Modified void addCookieField(String f) { }
        @StaticSideEffects @Independent(absent = true) @Modified Cookie[] getCookies() { return null; }
        @Modified void reset() { }
        @Modified void setCookies(@Independent(absent = true) @Modified Cookie[] cookies) { }
    }

    //public class Dispatcher implements RequestDispatcher
    @FinalFields
    @Independent(absent = true)
    class Dispatcher$ {
        static final String ERROR_EXCEPTION = null;
        static final String ERROR_EXCEPTION_TYPE = null;
        static final String ERROR_MESSAGE = null;
        static final String ERROR_REQUEST_URI = null;
        static final String ERROR_SERVLET_NAME = null;
        static final String ERROR_STATUS_CODE = null;
        static final String FORWARD_CONTEXT_PATH = null;
        static final String FORWARD_PATH_INFO = null;
        static final String FORWARD_QUERY_STRING = null;
        static final String FORWARD_REQUEST_URI = null;
        static final String FORWARD_SERVLET_PATH = null;
        static final String INCLUDE_CONTEXT_PATH = null;
        static final String INCLUDE_PATH_INFO = null;
        static final String INCLUDE_QUERY_STRING = null;
        static final String INCLUDE_REQUEST_URI = null;
        static final String INCLUDE_SERVLET_PATH = null;
        static final String __FORWARD_PREFIX = null;
        static final String __INCLUDE_PREFIX = null;
        static final String __JSP_FILE = null;
        Dispatcher$(@Independent(absent = true) @Modified ContextHandler contextHandler, String name) { }
        Dispatcher$(
            @Independent(absent = true) @Modified ContextHandler contextHandler,
            String uri,
            String pathInContext,
            String query) { }

        @StaticSideEffects @Modified
        void error(@Independent @Modified ServletRequest request, @Independent @Modified ServletResponse response) { }

        //override from javax.servlet.RequestDispatcher
        @StaticSideEffects @Modified
        void forward(@Independent @Modified ServletRequest request, @Independent @Modified ServletResponse response) { }

        //override from javax.servlet.RequestDispatcher
        @StaticSideEffects @Modified

        void include(
            @Independent(hc = true) @Modified ServletRequest request,
            @Independent @Modified ServletResponse response) { }
    }

    //public enum DispatcherType extends Enum<DispatcherType>
    @ImmutableContainer
    class DispatcherType$ {
        @Independent @NotModified static final DispatcherType ASYNC = null;
        @Independent @NotModified static final DispatcherType ERROR = null;
        @Independent @NotModified static final DispatcherType FORWARD = null;
        @Independent @NotModified static final DispatcherType INCLUDE = null;
        @Independent @NotModified static final DispatcherType REQUEST = null;
    }

    //public interface Handler implements LifeCycle, Destroyable
    @FinalFields
    @Independent
    class Handler$ {
        //override from org.eclipse.jetty.util.component.Destroyable
        @Modified
        void destroy() { }
        @Independent(absent = true) @NotModified Server getServer() { return null; }
        @Modified
        void handle(
            String arg0,
            @Independent(absent = true) @Modified Request arg1,
            @Independent(absent = true) @Modified HttpServletRequest arg2,
            @Independent(absent = true) @Modified HttpServletResponse arg3) { }
        @Modified void setServer(@Independent(absent = true) @Modified Server arg0) { }
    }

    //public interface HandlerContainer implements LifeCycle
    @FinalFields
    @io.codelaser.maddi.annotation.Container
    @Independent
    class HandlerContainer$ {
        @Independent @NotModified <T extends Handler> T getChildHandlerByClass(Class<T> arg0) { return null; }
        @Independent @NotModified Handler[] getChildHandlers() { return null; }
        @Independent @NotModified Handler[] getChildHandlersByClass(Class<?> arg0) { return null; }
        @Independent(absent = true) @NotModified Handler[] getHandlers() { return null; }
    }

    //public class HttpConnection implements Connection
    @Independent(absent = true)
    class HttpConnection$ {
        //public class Output extends HttpOutput
        @Independent(absent = true)
        class Output {
            //override from java.io.Closeable, java.io.OutputStream, java.lang.AutoCloseable, org.eclipse.jetty.server.HttpOutput
            @StaticSideEffects @Modified
            void close() { }

            //override from java.io.Flushable, java.io.OutputStream, org.eclipse.jetty.server.HttpOutput
            @StaticSideEffects @Modified
            void flush() { }

            //override from javax.servlet.ServletOutputStream, org.eclipse.jetty.server.HttpOutput
            @Modified
            void print(String s) { }
            @StaticSideEffects @Modified void sendContent(@Independent @Modified Object content) { }
            @Modified void sendResponse(@Independent(absent = true) @Modified Buffer response) { }
        }
        //public class OutputWriter extends HttpWriter
        @io.codelaser.maddi.annotation.Container @Independent(absent = true) class OutputWriter { }
        HttpConnection$(
            @Independent(absent = true) @Modified Connector connector,
            @Independent(absent = true) @Modified EndPoint endpoint,
            @Independent(absent = true) @Modified Server server) { }
        @NotModified void cancelTimeout(@Independent @Modified Timeout.Task task) { }
        //override from org.eclipse.jetty.io.Connection
        @NotModified
        void closed() { }
        @StaticSideEffects @Modified void commitResponse(boolean last) { }
        @StaticSideEffects @Modified void completeResponse() { }
        @StaticSideEffects @Modified void flushResponse() { }
        @Independent(hc = true) @NotModified @GetSet("_associatedObject") Object getAssociatedObject() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_connector") Connector getConnector() { return null; }
        @Independent(absent = true) @NotModified static HttpConnection getCurrentConnection() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_endp") EndPoint getEndPoint() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_generator") Generator getGenerator() { return null; }
        @StaticSideEffects @Independent(absent = true) @Modified ServletInputStream getInputStream() { return null; }
        @Independent(absent = true) @Modified ServletOutputStream getOutputStream() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_parser") Parser getParser() { return null; }
        @Independent(absent = true) @Modified PrintWriter getPrintWriter(String encoding) { return null; }
        @Independent(absent = true) @NotModified @GetSet("_request") Request getRequest() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_requestFields")
        HttpFields getRequestFields() { return null; }
        @NotModified @GetSet("_requests") int getRequests() { return 0; }
        @NotModified boolean getResolveNames() { return false; }
        @Independent(absent = true) @NotModified @GetSet("_response") Response getResponse() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_responseFields")
        HttpFields getResponseFields() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_server") Server getServer() { return null; }
        //override from org.eclipse.jetty.io.Connection
        @NotModified @GetSet("_timeStamp")
        long getTimeStamp() { return 0L; }

        //override from org.eclipse.jetty.io.Connection
        @StaticSideEffects @Independent(absent = true) @Modified
        Connection handle() { return null; }
        @Modified void include() { }
        @Modified void included() { }
        @NotModified boolean isConfidential(@Independent @Modified Request request) { return false; }
        @NotModified @GetSet("_expect100Continue") boolean isExpecting100Continues() { return false; }
        @NotModified @GetSet("_expect102Processing") boolean isExpecting102Processing() { return false; }
        //override from org.eclipse.jetty.io.Connection
        @NotModified
        boolean isIdle() { return false; }
        @NotModified boolean isIncluding() { return false; }
        @NotModified boolean isIntegral(@Independent @Modified Request request) { return false; }
        @NotModified boolean isResponseCommitted() { return false; }
        //override from org.eclipse.jetty.io.Connection
        @NotModified
        boolean isSuspended() { return false; }
        @StaticSideEffects @Modified void reset(boolean returnBuffers) { }
        @NotModified void scheduleTimeout(@Independent(absent = true) @Modified Timeout.Task task, long timeoutMs) { }
        @Modified @GetSet("_associatedObject")
        void setAssociatedObject(@Independent(absent = true) @NotModified Object associatedObject) { }
    }

    //public class HttpInput extends ServletInputStream
    @FinalFields
    @Independent(absent = true)
    class HttpInput$ {
        HttpInput$(@Independent(absent = true) @Modified HttpParser parser, long maxIdleTime) { }
        //override from java.io.InputStream
        @StaticSideEffects @Modified
        int available() { return 0; }

        //override from java.io.InputStream
        @StaticSideEffects @Modified
        int read() { return 0; }

        //override from java.io.InputStream
        @StaticSideEffects @Modified
        int read(@Independent @Modified byte[] b, int off, int len) { return 0; }
    }

    //public class HttpOutput extends ServletOutputStream
    @Independent(absent = true)
    class HttpOutput$ {
        HttpOutput$(@Independent(absent = true) @Modified AbstractGenerator generator, long maxIdleTime) { }
        //override from java.io.Closeable, java.io.OutputStream, java.lang.AutoCloseable
        @Modified
        void close() { }

        //override from java.io.Flushable, java.io.OutputStream
        @Modified
        void flush() { }
        @NotModified @GetSet("_closed") boolean isClosed() { return false; }
        @NotModified boolean isWritten() { return false; }
        //override from javax.servlet.ServletOutputStream
        @Modified
        void print(String s) { }
        @Modified void reopen() { }
        //override from java.io.OutputStream
        @Modified
        void write(@Independent @Modified byte[] b) { }

        //override from java.io.OutputStream
        @Modified
        void write(@Independent @Modified byte[] b, int off, int len) { }

        //override from java.io.OutputStream
        @Modified
        void write(int b) { }
    }

    //public class HttpWriter extends Writer
    @Independent(absent = true)
    class HttpWriter$ {
        static final int MAX_OUTPUT_CHARS = 0;
        HttpWriter$(@Independent(absent = true) @Modified HttpOutput out) { }
        //override from java.io.Closeable, java.io.Writer, java.lang.AutoCloseable
        @Modified
        void close() { }

        //override from java.io.Flushable, java.io.Writer
        @Modified
        void flush() { }
        @Modified void setCharacterEncoding(String encoding) { }
        //override from java.io.Writer
        @Modified
        void write(String s, int offset, int length) { }

        //override from java.io.Writer
        @Modified
        void write(@Independent @Modified char[] s, int offset, int length) { }
    }

    //public class InclusiveByteRange
    @Independent
    class InclusiveByteRange$ {
        InclusiveByteRange$(long first, long last) { }
        @NotModified @GetSet("first") long getFirst() { return 0L; }
        @NotModified long getFirst(long size) { return 0L; }
        @NotModified @GetSet("last") long getLast() { return 0L; }
        @NotModified long getLast(long size) { return 0L; }
        @NotModified long getSize(long size) { return 0L; }
        @StaticSideEffects @Independent @NotModified
        static List satisfiableRanges(@Independent @Modified Enumeration headers, long size) { return null; }
        @UnmodifiableView @NotModified static String to416HeaderRangeString(long size) { return null; }
        @UnmodifiableView @NotModified String toHeaderRangeString(long size) { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class LocalConnector extends AbstractConnector
    @Independent(absent = true)
    class LocalConnector$ {
        LocalConnector$() { }
        //override from org.eclipse.jetty.server.Connector
        @NotModified
        void close() { }
        @Modified void executeRequest(String rawRequest) { }
        //override from org.eclipse.jetty.server.Connector
        @Fluent @Independent @NotModified
        Object getConnection() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getLocalPort() { return 0; }
        @UnmodifiableView @StaticSideEffects @Modified String getResponses(String requests) { return null; }
        @UnmodifiableView @StaticSideEffects @Modified
        String getResponses(String requests, boolean keepOpen) { return null; }

        @Independent(absent = true) @Modified
        ByteArrayBuffer getResponses(@Independent @Modified ByteArrayBuffer requestsBuffer, boolean keepOpen) {
            return null;
        }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        void open() { }
    }

    //public class NCSARequestLog extends AbstractLifeCycle implements RequestLog
    @Independent(absent = true)
    class NCSARequestLog$ {
        NCSARequestLog$() { }
        NCSARequestLog$(String filename) { }
        @UnmodifiableView @NotModified String getDatedFilename() { return null; }
        @NotModified @GetSet("_filename") String getFilename() { return null; }
        @NotModified @GetSet("_filenameDateFormat") String getFilenameDateFormat() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_ignorePaths") String[] getIgnorePaths() { return null; }
        @NotModified @GetSet("_logCookies") boolean getLogCookies() { return false; }
        @NotModified @GetSet("_logDateFormat") String getLogDateFormat() { return null; }
        @NotModified @GetSet("_logLatency") boolean getLogLatency() { return false; }
        @Independent @NotModified @GetSet("_logLocale") Locale getLogLocale() { return null; }
        @NotModified @GetSet("_logServer") boolean getLogServer() { return false; }
        @NotModified @GetSet("_logTimeZone") String getLogTimeZone() { return null; }
        @NotModified @GetSet("_preferProxiedForAddress") boolean getPreferProxiedForAddress() { return false; }
        @NotModified @GetSet("_retainDays") int getRetainDays() { return 0; }
        @NotModified @GetSet("_append") boolean isAppend() { return false; }
        @NotModified @GetSet("_extended") boolean isExtended() { return false; }
        @NotModified @GetSet("_logDispatch") boolean isLogDispatch() { return false; }
        //override from org.eclipse.jetty.server.RequestLog
        @StaticSideEffects @Modified
        void log(@Independent @Modified Request request, @Independent @NotModified Response response) { }
        @Modified @GetSet("_append") void setAppend(boolean append) { }
        @Modified @GetSet("_extended") void setExtended(boolean extended) { }
        @Modified @GetSet("_filename") void setFilename(String filename) { }
        @Modified @GetSet("_filenameDateFormat") void setFilenameDateFormat(String logFileDateFormat) { }
        @Modified @GetSet("_ignorePaths")
        void setIgnorePaths(@Independent(absent = true) @NotModified String[] ignorePaths) { }
        @Modified @GetSet("_logCookies") void setLogCookies(boolean logCookies) { }
        @Modified @GetSet("_logDateFormat") void setLogDateFormat(String format) { }
        @Modified @GetSet("_logDispatch") void setLogDispatch(boolean value) { }
        @Modified @GetSet("_logLatency") void setLogLatency(boolean logLatency) { }
        @Modified @GetSet("_logLocale")
        void setLogLocale(@Independent(absent = true) @NotModified Locale logLocale) { }
        @Modified @GetSet("_logServer") void setLogServer(boolean logServer) { }
        @Modified @GetSet("_logTimeZone") void setLogTimeZone(String tz) { }
        @Modified @GetSet("_preferProxiedForAddress")
        void setPreferProxiedForAddress(boolean preferProxiedForAddress) { }
        @Modified @GetSet("_retainDays") void setRetainDays(int retainDays) { }
    }

    //public class Request implements HttpServletRequest
    @Independent(absent = true)
    class Request$ {
        Request$() { }
        Request$(@Independent(absent = true) @Modified HttpConnection connection) { }
        @Modified void addEventListener(@Independent(absent = true) @Modified EventListener listener) { }
        @StaticSideEffects @Modified void extractParameters() { }
        //override from javax.servlet.ServletRequest
        @Independent(absent = true) @NotModified
        AsyncContext getAsyncContext() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_async")
        AsyncContinuation getAsyncContinuation() { return null; }

        //override from javax.servlet.ServletRequest
        @Independent(absent = true) @NotModified
        Object getAttribute(String name) { return null; }

        //override from javax.servlet.ServletRequest
        @Independent(hc = true) @NotModified
        Enumeration getAttributeNames() { return null; }
        @Independent(absent = true) @Modified Attributes getAttributes() { return null; }
        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @Modified
        String getAuthType() { return null; }

        @Independent(hc = true) @NotModified @GetSet("_authentication")
        Authentication getAuthentication() { return null; }

        //override from javax.servlet.ServletRequest
        @NotModified @GetSet("_characterEncoding")
        String getCharacterEncoding() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_connection") HttpConnection getConnection() { return null; }
        //override from javax.servlet.ServletRequest
        @Modified
        int getContentLength() { return 0; }
        @NotModified long getContentRead() { return 0L; }
        //override from javax.servlet.ServletRequest
        @UnmodifiableView @NotModified
        String getContentType() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_context")
        ContextHandler.Context getContext() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified @GetSet("_contextPath")
        String getContextPath() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Independent(absent = true) @Modified
        Cookie[] getCookies() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Modified
        long getDateHeader(String name) { return 0L; }
        @NotModified @GetSet("_dispatchTime") long getDispatchTime() { return 0L; }
        //override from javax.servlet.ServletRequest
        @Independent @NotModified @GetSet("_dispatcherType")
        DispatcherType getDispatcherType() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @StaticSideEffects @Modified
        String getHeader(String name) { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        Enumeration getHeaderNames() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Independent @NotModified
        Enumeration getHeaders(String name) { return null; }
        @NotModified @GetSet("_inputState") int getInputState() { return 0; }
        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent(absent = true) @Modified
        ServletInputStream getInputStream() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Modified
        int getIntHeader(String name) { return 0; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @NotModified
        String getLocalAddr() { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @NotModified
        String getLocalName() { return null; }

        //override from javax.servlet.ServletRequest
        @NotModified
        int getLocalPort() { return 0; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @StaticSideEffects @Independent @NotModified
        Locale getLocale() { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent(hc = true) @NotModified
        Enumeration getLocales() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified @GetSet("_method")
        String getMethod() { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @StaticSideEffects @Modified
        String getParameter(String name) { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @StaticSideEffects @Independent(hc = true) @Modified
        Map getParameterMap() { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent(hc = true) @Modified
        Enumeration getParameterNames() { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent @Modified
        String[] getParameterValues(String name) { return null; }

        @Independent(absent = true) @NotModified @GetSet("_parameters")
        MultiMap<String> getParameters() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified @GetSet("_pathInfo")
        String getPathInfo() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @StaticSideEffects @NotModified
        String getPathTranslated() { return null; }

        //override from javax.servlet.ServletRequest
        @NotModified @GetSet("_protocol")
        String getProtocol() { return null; }
        @NotModified @GetSet("_queryEncoding") String getQueryEncoding() { return null; }
        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @Modified
        String getQueryString() { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent(absent = true) @Modified
        BufferedReader getReader() { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @StaticSideEffects @NotModified
        String getRealPath(String path) { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @NotModified
        String getRemoteAddr() { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @NotModified
        String getRemoteHost() { return null; }

        //override from javax.servlet.ServletRequest
        @NotModified
        int getRemotePort() { return 0; }

        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @Modified
        String getRemoteUser() { return null; }

        @Independent @NotModified
        static Request getRequest(@Independent(dependentReturnValue = true) @NotModified HttpServletRequest request) { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Independent @NotModified
        RequestDispatcher getRequestDispatcher(String path) { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @Modified
        String getRequestURI() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Independent @Modified
        StringBuffer getRequestURL() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified @GetSet("_requestedSessionId")
        String getRequestedSessionId() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified UserIdentity getResolvedUserIdentity() { return null; }
        @Independent(absent = true) @NotModified Response getResponse() { return null; }
        @StaticSideEffects @Independent @Modified StringBuilder getRootURL() { return null; }
        //override from javax.servlet.ServletRequest
        @NotModified @GetSet("_scheme")
        String getScheme() { return null; }

        //override from javax.servlet.ServletRequest
        @UnmodifiableView @StaticSideEffects @Modified
        String getServerName() { return null; }

        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Modified
        int getServerPort() { return 0; }

        //override from javax.servlet.ServletRequest
        @Independent(absent = true) @NotModified @GetSet("_context")
        ServletContext getServletContext() { return null; }
        @UnmodifiableView @NotModified String getServletName() { return null; }
        //override from javax.servlet.http.HttpServletRequest
        @UnmodifiableView @Modified
        String getServletPath() { return null; }
        @Independent(absent = true) @NotModified ServletResponse getServletResponse() { return null; }
        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Independent(absent = true) @Modified
        HttpSession getSession() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Independent(absent = true) @Modified
        HttpSession getSession(boolean create) { return null; }

        @Independent(absent = true) @NotModified @GetSet("_sessionManager")
        SessionManager getSessionManager() { return null; }
        @NotModified @GetSet("_timeStamp") long getTimeStamp() { return 0L; }
        @StaticSideEffects @Independent(absent = true) @Modified Buffer getTimeStampBuffer() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_uri") HttpURI getUri() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified UserIdentity getUserIdentity() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_scope")
        UserIdentity.Scope getUserIdentityScope() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent(hc = true) @Modified
        Principal getUserPrincipal() { return null; }

        //override from javax.servlet.ServletRequest
        @NotModified
        boolean isAsyncStarted() { return false; }

        //override from javax.servlet.ServletRequest
        @NotModified @GetSet("_asyncSupported")
        boolean isAsyncSupported() { return false; }
        @NotModified @GetSet("_handled") boolean isHandled() { return false; }
        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromCookie() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromURL() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromUrl() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @StaticSideEffects @Modified
        boolean isRequestedSessionIdValid() { return false; }

        //override from javax.servlet.ServletRequest
        @NotModified
        boolean isSecure() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @Modified
        boolean isUserInRole(String role) { return false; }
        @StaticSideEffects @Modified void mergeQueryString(String query) { }
        @Independent(absent = true) @NotModified
        HttpSession recoverNewSession(@Independent @NotModified Object key) { return null; }

        //override from javax.servlet.ServletRequest
        @Modified
        void removeAttribute(String name) { }
        @Modified void removeEventListener(@Independent @NotModified EventListener listener) { }
        @Modified
        void saveNewSession(
            @Independent(hc = true) @NotModified Object key,
            @Independent(absent = true) @NotModified HttpSession session) { }
        @Modified @GetSet("_asyncSupported") void setAsyncSupported(boolean supported) { }
        //override from javax.servlet.ServletRequest
        @StaticSideEffects @Modified
        void setAttribute(String name, @Independent @Modified Object value) { }

        @Modified @GetSet("_attributes")
        void setAttributes(@Independent(absent = true) @Modified Attributes attributes) { }

        @Modified @GetSet("_authentication")
        void setAuthentication(@Independent(absent = true) @Modified Authentication authentication) { }

        //override from javax.servlet.ServletRequest
        @Modified
        void setCharacterEncoding(String encoding) { }
        @Modified @GetSet("_characterEncoding") void setCharacterEncodingUnchecked(String encoding) { }
        @StaticSideEffects @Modified void setContentType(String contentType) { }
        @Modified void setContext(@Independent(absent = true) @Modified ContextHandler.Context context) { }
        @Modified @GetSet("_contextPath") void setContextPath(String contextPath) { }
        @Modified void setCookies(@Independent(absent = true) @Modified Cookie[] cookies) { }
        @Modified @GetSet("_dispatchTime") void setDispatchTime(long value) { }
        @Modified @GetSet("_dispatcherType")
        void setDispatcherType(@Independent(absent = true) @NotModified DispatcherType type) { }
        @Modified @GetSet("_handled") void setHandled(boolean h) { }
        @Modified @GetSet("_method") void setMethod(String method) { }
        @Modified void setParameters(@Independent(absent = true) @Modified MultiMap<String> parameters) { }
        @Modified @GetSet("_pathInfo") void setPathInfo(String pathInfo) { }
        @Modified @GetSet("_protocol") void setProtocol(String protocol) { }
        @Modified void setQueryEncoding(String queryEncoding) { }
        @Modified @GetSet("_queryString") void setQueryString(String queryString) { }
        @Modified @GetSet("_remoteAddr") void setRemoteAddr(String addr) { }
        @Modified @GetSet("_remoteHost") void setRemoteHost(String host) { }
        @Modified @GetSet("_requestURI") void setRequestURI(String requestURI) { }
        @Modified @GetSet("_requestedSessionId") void setRequestedSessionId(String requestedSessionId) { }
        @Modified @GetSet("_requestedSessionIdFromCookie")
        void setRequestedSessionIdFromCookie(boolean requestedSessionIdCookie) { }
        @Modified @GetSet("_scheme") void setScheme(String scheme) { }
        @Modified @GetSet("_serverName") void setServerName(String host) { }
        @Modified @GetSet("_port") void setServerPort(int port) { }
        @Modified @GetSet("_servletPath") void setServletPath(String servletPath) { }
        @Modified @GetSet("_session") void setSession(@Independent(absent = true) @Modified HttpSession session) { }
        @Modified @GetSet("_sessionManager")
        void setSessionManager(@Independent(absent = true) @Modified SessionManager sessionManager) { }
        @Modified @GetSet("_timeStamp") void setTimeStamp(long ts) { }
        @Modified @GetSet("_uri") void setUri(@Independent(absent = true) @Modified HttpURI uri) { }
        @Modified @GetSet("_scope")
        void setUserIdentityScope(@Independent(absent = true) @Modified UserIdentity.Scope scope) { }

        //override from javax.servlet.ServletRequest
        @Independent(absent = true) @Modified
        AsyncContext startAsync() { return null; }

        //override from javax.servlet.ServletRequest
        @Independent(absent = true) @Modified

        AsyncContext startAsync(
            @Independent @Modified ServletRequest servletRequest,
            @Independent @Modified ServletResponse servletResponse) { return null; }
        @Modified boolean takeNewContext() { return false; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public interface RequestLog implements LifeCycle
    @FinalFields
    @Independent
    class RequestLog$ {
        @Modified void log(@Independent @Modified Request arg0, @Independent @NotModified Response arg1) { }
    }

    //public class ResourceCache
    @Independent(absent = true)
    class ResourceCache$ {
        //public class Content implements HttpContent
        @Independent(absent = true)
        class Content {
            //override from org.eclipse.jetty.http.HttpContent
            @NotModified @GetSet("_length")
            long getContentLength() { return 0L; }

            //override from org.eclipse.jetty.http.HttpContent
            @Independent(absent = true) @NotModified @GetSet("_contentType")
            Buffer getContentType() { return null; }

            //override from org.eclipse.jetty.http.HttpContent
            @StaticSideEffects @Independent(absent = true) @Modified
            Buffer getDirectBuffer() { return null; }

            //override from org.eclipse.jetty.http.HttpContent
            @StaticSideEffects @Independent(absent = true) @Modified
            Buffer getIndirectBuffer() { return null; }

            //override from org.eclipse.jetty.http.HttpContent
            @StaticSideEffects @Independent(absent = true) @Modified
            InputStream getInputStream() { return null; }
            @NotModified @GetSet("_key") String getKey() { return null; }
            //override from org.eclipse.jetty.http.HttpContent
            @Independent(absent = true) @NotModified @GetSet("_lastModifiedBytes")
            Buffer getLastModified() { return null; }

            //override from org.eclipse.jetty.http.HttpContent
            @Independent(absent = true) @NotModified @GetSet("_resource")
            Resource getResource() { return null; }
            @NotModified boolean isCached() { return false; }
            @NotModified boolean isMiss() { return false; }
            //override from org.eclipse.jetty.http.HttpContent
            @NotModified
            void release() { }

            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
        }

        ResourceCache$(
            @Independent(absent = true) @Modified ResourceCache parent,
            @Independent(absent = true) @Modified ResourceFactory factory,
            @Independent(absent = true) @NotModified MimeTypes mimeTypes) { }

        ResourceCache$(
            @Independent(absent = true) @Modified ResourceCache parent,
            @Independent(absent = true) @Modified ResourceFactory factory,
            @Independent(absent = true) @NotModified MimeTypes mimeTypes,
            boolean useFileMappedBuffer) { }
        @Modified void flushCache() { }
        @NotModified int getCachedFiles() { return 0; }
        @NotModified int getCachedSize() { return 0; }
        @NotModified @GetSet("_maxCacheSize") int getMaxCacheSize() { return 0; }
        @NotModified @GetSet("_maxCachedFileSize") int getMaxCachedFileSize() { return 0; }
        @NotModified @GetSet("_maxCachedFiles") int getMaxCachedFiles() { return 0; }
        @NotModified @GetSet("_useFileMappedBuffer") boolean isUseFileMappedBuffer() { return false; }
        @StaticSideEffects @Independent(absent = true) @Modified
        HttpContent lookup(String pathInContext) { return null; }
        @Modified void setMaxCacheSize(int maxCacheSize) { }
        @Modified void setMaxCachedFileSize(int maxCachedFileSize) { }
        @Modified void setMaxCachedFiles(int maxCachedFiles) { }
        @Modified @GetSet("_useFileMappedBuffer") void setUseFileMappedBuffer(boolean useFileMappedBuffer) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class Response implements HttpServletResponse
    @Independent(absent = true)
    class Response$ {
        static final int NONE = 0;
        static final String SET_INCLUDE_HEADER_PREFIX = null;
        static final int STREAM = 0;
        static final int WRITER = 0;
        Response$(@Independent(absent = true) @Modified HttpConnection connection) { }
        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void addCookie(@Independent @Modified Cookie cookie) { }
        @StaticSideEffects @Modified void addCookie(@Independent @NotModified HttpCookie cookie) { }
        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void addDateHeader(String name, long date) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void addHeader(String name, String value) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void addIntHeader(String name, int value) { }
        @StaticSideEffects @Modified void complete() { }
        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @NotModified
        boolean containsHeader(String name) { return false; }

        //override from javax.servlet.http.HttpServletResponse
        @UnmodifiableView @StaticSideEffects @Modified
        String encodeRedirectURL(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @UnmodifiableView @StaticSideEffects @Modified
        String encodeRedirectUrl(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @UnmodifiableView @StaticSideEffects @Modified
        String encodeURL(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @UnmodifiableView @StaticSideEffects @Modified
        String encodeUrl(String url) { return null; }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void flushBuffer() { }
        @Modified void fwdReset() { }
        //override from javax.servlet.ServletResponse
        @Modified
        int getBufferSize() { return 0; }

        //override from javax.servlet.ServletResponse
        @UnmodifiableView @Modified
        String getCharacterEncoding() { return null; }
        @NotModified long getContentCount() { return 0L; }
        //override from javax.servlet.ServletResponse
        @NotModified @GetSet("_contentType")
        String getContentType() { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @UnmodifiableView @StaticSideEffects @Modified
        String getHeader(String name) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Independent @NotModified
        Enumeration getHeaders(String name) { return null; }
        @Independent(absent = true) @NotModified HttpFields getHttpFields() { return null; }
        //override from javax.servlet.ServletResponse
        @UnmodifiableView @Independent @NotModified
        Locale getLocale() { return null; }

        //override from javax.servlet.ServletResponse
        @Independent(absent = true) @Modified
        ServletOutputStream getOutputStream() { return null; }
        @NotModified @GetSet("_reason") String getReason() { return null; }
        //override from javax.servlet.http.HttpServletResponse
        @NotModified @GetSet("_status")
        int getStatus() { return 0; }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Independent(absent = true) @Modified
        PrintWriter getWriter() { return null; }

        //override from javax.servlet.ServletResponse
        @NotModified
        boolean isCommitted() { return false; }
        @NotModified boolean isOutputing() { return false; }
        @NotModified boolean isWriting() { return false; }
        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void reset() { }

        //override from javax.servlet.ServletResponse
        @Modified
        void resetBuffer() { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void sendError(int sc) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void sendError(int code, String message) { }
        @StaticSideEffects @Modified void sendProcessing() { }
        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void sendRedirect(String location) { }

        //override from javax.servlet.ServletResponse
        @Modified
        void setBufferSize(int size) { }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void setCharacterEncoding(String encoding) { }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void setContentLength(int len) { }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void setContentType(String contentType) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void setDateHeader(String name, long date) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void setHeader(String name, String value) { }

        //override from javax.servlet.http.HttpServletResponse
        @StaticSideEffects @Modified
        void setIntHeader(String name, int value) { }

        //override from javax.servlet.ServletResponse
        @StaticSideEffects @Modified
        void setLocale(@Independent @NotModified Locale locale) { }
        @StaticSideEffects @Modified void setLongContentLength(long len) { }
        //override from javax.servlet.http.HttpServletResponse
        @Modified
        void setStatus(int sc) { }

        //override from javax.servlet.http.HttpServletResponse
        @Modified
        void setStatus(int sc, String sm) { }

        //override from java.lang.Object
        @UnmodifiableView @StaticSideEffects @Modified
        public String toString() { return null; }
    }

    //public class Server extends HandlerWrapper implements Attributes
    @Independent(absent = true)
    class Server$ {
        //public interface Graceful implements Handler
        @FinalFields
        @io.codelaser.maddi.annotation.Container
        @Independent(absent = true)
        class Graceful { @Modified void setShutdown(boolean arg0) { } }
        @StaticSideEffects Server$() { }
        @StaticSideEffects Server$(int port) { }
        @StaticSideEffects Server$(@Independent @NotModified InetSocketAddress addr) { }
        //override from org.eclipse.jetty.util.component.AggregateLifeCycle
        @Modified
        boolean addBean(@Independent(hc = true) @Modified Object o) { return false; }
        @StaticSideEffects @Modified void addConnector(@Independent(absent = true) @Modified Connector connector) { }
        @Modified void addLifeCycle(@Independent(hc = true) @Modified LifeCycle c) { }
        //override from org.eclipse.jetty.util.Attributes
        @Modified
        void clearAttributes() { }

        //override from org.eclipse.jetty.server.handler.AbstractHandlerContainer, org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Dumpable
        @NotModified
        void dump(@Independent @Modified Appendable out, String indent) { }

        //override from org.eclipse.jetty.util.Attributes
        @UnmodifiableView @Independent(hc = true) @NotModified
        Object getAttribute(String name) { return null; }

        //override from org.eclipse.jetty.util.Attributes
        @Independent(hc = true) @NotModified
        Enumeration getAttributeNames() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_connectors") Connector[] getConnectors() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_container") Container getContainer() { return null; }
        @NotModified @GetSet("_graceful") int getGracefulShutdown() { return 0; }
        @NotModified @GetSet("_maxCookieVersion") int getMaxCookieVersion() { return 0; }
        @NotModified @GetSet("_sendDateHeader") boolean getSendDateHeader() { return false; }
        @NotModified @GetSet("_sendServerVersion") boolean getSendServerVersion() { return false; }
        @Independent(absent = true) @NotModified @GetSet("_sessionIdManager")
        SessionIdManager getSessionIdManager() { return null; }
        @NotModified @GetSet("_stopAtShutdown") boolean getStopAtShutdown() { return false; }
        @Independent(absent = true) @NotModified @GetSet("_threadPool") ThreadPool getThreadPool() { return null; }
        @UnmodifiableView @NotModified static String getVersion() { return null; }
        @StaticSideEffects @Modified void handle(@Independent @Modified HttpConnection connection) { }
        @StaticSideEffects @Modified void handleAsync(@Independent @Modified HttpConnection connection) { }
        @NotModified @GetSet("_dumpAfterStart") boolean isDumpAfterStart() { return false; }
        @NotModified @GetSet("_dumpBeforeStop") boolean isDumpBeforeStop() { return false; }
        @Modified void join() { }
        @NotModified static void main(@Independent @NotModified String... args) { }
        //override from org.eclipse.jetty.util.Attributes
        @Modified
        void removeAttribute(String name) { }

        //override from org.eclipse.jetty.util.component.AggregateLifeCycle
        @Modified
        boolean removeBean(@Independent @NotModified Object o) { return false; }
        @StaticSideEffects @Modified void removeConnector(@Independent @NotModified Connector connector) { }
        @Modified void removeLifeCycle(@Independent @NotModified LifeCycle c) { }
        //override from org.eclipse.jetty.util.Attributes
        @Modified
        void setAttribute(String name, @Independent(hc = true) @NotModified Object attribute) { }

        @StaticSideEffects @Modified
        void setConnectors(@Independent(absent = true) @Modified Connector[] connectors) { }
        @Modified @GetSet("_dumpAfterStart") void setDumpAfterStart(boolean dumpAfterStart) { }
        @Modified @GetSet("_dumpBeforeStop") void setDumpBeforeStop(boolean dumpBeforeStop) { }
        @Modified @GetSet("_graceful") void setGracefulShutdown(int timeoutMS) { }
        @Modified @GetSet("_maxCookieVersion") void setMaxCookieVersion(int maxCookieVersion) { }
        @Modified @GetSet("_sendDateHeader") void setSendDateHeader(boolean sendDateHeader) { }
        @Modified @GetSet("_sendServerVersion") void setSendServerVersion(boolean sendServerVersion) { }
        @StaticSideEffects @Modified
        void setSessionIdManager(@Independent(absent = true) @Modified SessionIdManager sessionIdManager) { }
        @StaticSideEffects @Modified void setStopAtShutdown(boolean stop) { }
        @StaticSideEffects @Modified
        void setThreadPool(@Independent(absent = true) @Modified ThreadPool threadPool) { }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class ServletRequestHttpWrapper extends ServletRequestWrapper implements HttpServletRequest
    @FinalFields
    @io.codelaser.maddi.annotation.Container
    @Independent(absent = true)
    class ServletRequestHttpWrapper$ {
        ServletRequestHttpWrapper$(@Independent @NotModified ServletRequest request) { }
        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getAuthType() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getContextPath() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        Cookie[] getCookies() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        long getDateHeader(String name) { return 0L; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getHeader(String name) { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        Enumeration getHeaderNames() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        Enumeration getHeaders(String name) { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        int getIntHeader(String name) { return 0; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getMethod() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getPathInfo() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getPathTranslated() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getQueryString() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getRemoteUser() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getRequestURI() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        StringBuffer getRequestURL() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getRequestedSessionId() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        String getServletPath() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        HttpSession getSession() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        HttpSession getSession(boolean create) { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @Independent @NotModified
        Principal getUserPrincipal() { return null; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromCookie() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromURL() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdFromUrl() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isRequestedSessionIdValid() { return false; }

        //override from javax.servlet.http.HttpServletRequest
        @NotModified
        boolean isUserInRole(String role) { return false; }
    }

    //public class ServletResponseHttpWrapper extends ServletResponseWrapper implements HttpServletResponse
    @FinalFields
    @io.codelaser.maddi.annotation.Container
    @Independent(absent = true)
    class ServletResponseHttpWrapper$ {
        ServletResponseHttpWrapper$(@Independent @NotModified ServletResponse response) { }
        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void addCookie(@Independent @NotModified Cookie cookie) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void addDateHeader(String name, long date) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void addHeader(String name, String value) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void addIntHeader(String name, int value) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        boolean containsHeader(String name) { return false; }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        String encodeRedirectURL(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        String encodeRedirectUrl(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        String encodeURL(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        String encodeUrl(String url) { return null; }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void sendError(int sc) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void sendError(int sc, String msg) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void sendRedirect(String location) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void setDateHeader(String name, long date) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void setHeader(String name, String value) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void setIntHeader(String name, int value) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void setStatus(int sc) { }

        //override from javax.servlet.http.HttpServletResponse
        @NotModified
        void setStatus(int sc, String sm) { }
    }

    //public interface SessionIdManager implements LifeCycle
    @FinalFields
    @Independent
    class SessionIdManager$ {
        @Modified void addSession(@Independent(absent = true) @Modified HttpSession arg0) { }
        @UnmodifiableView @NotModified String getClusterId(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String getNodeId(String arg0, @Independent @Modified HttpServletRequest arg1) { return null; }
        @NotModified String getWorkerName() { return null; }
        @Modified boolean idInUse(String arg0) { return false; }
        @Modified void invalidateAll(String arg0) { }
        @UnmodifiableView @Modified
        String newSessionId(@Independent @Modified HttpServletRequest arg0, long arg1) { return null; }
        @Modified void removeSession(@Independent @Modified HttpSession arg0) { }
    }

    //public interface SessionManager implements LifeCycle
    @FinalFields
    @Independent
    class SessionManager$ {
        static final String __CheckRemoteSessionEncoding = null;
        static final String __DefaultSessionCookie = null;
        static final String __DefaultSessionDomain = null;
        static final String __DefaultSessionIdPathParameterName = null;
        static final String __MaxAgeProperty = null;
        static final String __SessionCookieProperty = null;
        static final String __SessionDomainProperty = null;
        static final String __SessionIdPathParameterNameProperty = null;
        static final String __SessionPathProperty = null;
        @UnmodifiableView @Independent @NotModified
        HttpCookie access(@Independent @Modified HttpSession arg0, boolean arg1) { return null; }
        @Modified void addEventListener(@Independent(absent = true) @Modified EventListener arg0) { }
        @Modified void clearEventListeners() { }
        @NotModified void complete(@Independent @Modified HttpSession arg0) { }
        @UnmodifiableView @NotModified String getClusterId(@Independent @NotModified HttpSession arg0) { return null; }
        @NotModified boolean getHttpOnly() { return false; }
        @Independent @Modified HttpSession getHttpSession(String arg0) { return null; }
        @Independent(absent = true) @NotModified SessionIdManager getIdManager() { return null; }
        @NotModified int getMaxCookieAge() { return 0; }
        @NotModified int getMaxInactiveInterval() { return 0; }
        @Independent(absent = true) @NotModified SessionIdManager getMetaManager() { return null; }
        @UnmodifiableView @NotModified String getNodeId(@Independent @NotModified HttpSession arg0) { return null; }
        @NotModified boolean getSecureCookies() { return false; }
        @NotModified String getSessionCookie() { return null; }
        @UnmodifiableView @Independent @NotModified
        HttpCookie getSessionCookie(@Independent @NotModified HttpSession arg0, String arg1, boolean arg2) { return null; }
        @NotModified String getSessionDomain() { return null; }
        @NotModified String getSessionIdPathParameterName() { return null; }
        @NotModified String getSessionIdPathParameterNamePrefix() { return null; }
        @NotModified String getSessionPath() { return null; }
        @NotModified boolean isCheckingRemoteSessionIdEncoding() { return false; }
        @NotModified boolean isUsingCookies() { return false; }
        @NotModified boolean isValid(@Independent @NotModified HttpSession arg0) { return false; }
        @Independent(absent = true) @Modified
        HttpSession newHttpSession(@Independent @Modified HttpServletRequest arg0) { return null; }
        @Modified void removeEventListener(@Independent @NotModified EventListener arg0) { }
        @Modified void setCheckingRemoteSessionIdEncoding(boolean arg0) { }
        @Modified void setIdManager(@Independent(absent = true) @Modified SessionIdManager arg0) { }
        @Modified void setMaxCookieAge(int arg0) { }
        @Modified void setMaxInactiveInterval(int arg0) { }
        @Modified void setSessionCookie(String arg0) { }
        @Modified void setSessionDomain(String arg0) { }
        @Modified void setSessionHandler(@Independent(absent = true) @Modified SessionHandler arg0) { }
        @Modified void setSessionIdPathParameterName(String arg0) { }
        @Modified void setSessionPath(String arg0) { }
    }

    //public interface UserIdentity
    @FinalFields
    @io.codelaser.maddi.annotation.Container
    @Independent(absent = true)
    class UserIdentity$ {
        @Independent @NotModified static final UserIdentity UNAUTHENTICATED_IDENTITY = null;
        //interface Scope
        @FinalFields
        @io.codelaser.maddi.annotation.Container
        @Independent(absent = true)
        class Scope {
            @UnmodifiableView @Modified String getContextPath() { return null; }
            @Modified String getName() { return null; }
            @Independent(absent = true) @NotModified Map<String, String> getRoleRefMap() { return null; }
        }

        //interface UnauthenticatedUserIdentity implements UserIdentity
        @FinalFields
        @io.codelaser.maddi.annotation.Container
        @Independent(absent = true)
        class UnauthenticatedUserIdentity { }
        @Independent(absent = true) @NotModified Subject getSubject() { return null; }
        @Independent(absent = true) @NotModified Principal getUserPrincipal() { return null; }
        @NotModified
        boolean isUserInRole(String arg0, @Independent @NotModified UserIdentity.Scope arg1) { return false; }
    }
}
