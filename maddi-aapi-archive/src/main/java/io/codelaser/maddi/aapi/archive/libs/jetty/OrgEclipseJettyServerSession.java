package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.io.File;
import java.io.InputStream;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.*;
import javax.servlet.ServletContext;
import javax.servlet.http.*;
import org.eclipse.jetty.http.HttpCookie;
import org.eclipse.jetty.server.*;
import org.eclipse.jetty.server.session.AbstractSessionManager;
import org.eclipse.jetty.server.session.JDBCSessionManager;
import org.eclipse.jetty.server.session.SessionHandler;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgEclipseJettyServerSession {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.session";
    //public abstract class AbstractSessionIdManager extends AbstractLifeCycle implements SessionIdManager
    @Independent(absent = true)
    class AbstractSessionIdManager$ {
        AbstractSessionIdManager$() { }
        AbstractSessionIdManager$(@Independent(absent = true) @Modified Random random) { }
        @Independent(absent = true) @NotModified @GetSet("_random") Random getRandom() { return null; }
        //override from org.eclipse.jetty.server.SessionIdManager
        @NotModified @GetSet("_workerName")
        String getWorkerName() { return null; }
        @StaticSideEffects @Modified void initRandom() { }
        //override from org.eclipse.jetty.server.SessionIdManager
        @UnmodifiableView @Modified
        String newSessionId(@Independent @Modified HttpServletRequest request, long created) { return null; }
        @Modified void setRandom(@Independent(absent = true) @Modified Random random) { }
        @Modified @GetSet("_workerName") void setWorkerName(String workerName) { }
    }

    //public abstract class AbstractSessionManager extends AbstractLifeCycle implements SessionManager
    @Independent(absent = true)
    class AbstractSessionManager$ {
        static final int __distantFuture = 0;
        //public static class NullSessionContext implements HttpSessionContext
        @FinalFields
        @Container
        @Independent
        class NullSessionContext {
            //override from javax.servlet.http.HttpSessionContext
            @Independent @NotModified
            Enumeration getIds() { return null; }

            //override from javax.servlet.http.HttpSessionContext
            @Independent @NotModified
            HttpSession getSession(String id) { return null; }
        }

        //public abstract class Session implements AbstractSessionManager.SessionIf, Serializable
        @Independent(absent = true)
        class Session {
            //override from javax.servlet.http.HttpSession
            @UnmodifiableView @Independent(hc = true) @Modified
            Object getAttribute(String name) { return null; }

            //override from javax.servlet.http.HttpSession
            @Independent @Modified
            Enumeration getAttributeNames() { return null; }
            @NotModified @GetSet("_cookieSet") long getCookieSetTime() { return 0L; }
            //override from javax.servlet.http.HttpSession
            @Modified
            long getCreationTime() { return 0L; }

            //override from javax.servlet.http.HttpSession
            @UnmodifiableView @NotModified
            String getId() { return null; }

            //override from javax.servlet.http.HttpSession
            @Modified
            long getLastAccessedTime() { return 0L; }

            //override from javax.servlet.http.HttpSession
            @Modified
            int getMaxInactiveInterval() { return 0; }

            //override from javax.servlet.http.HttpSession
            @Independent(absent = true) @NotModified
            ServletContext getServletContext() { return null; }

            //override from org.eclipse.jetty.server.session.AbstractSessionManager.SessionIf
            @Fluent @Independent @NotModified
            AbstractSessionManager.Session getSession() { return null; }

            //override from javax.servlet.http.HttpSession
            @Independent(absent = true) @Modified
            HttpSessionContext getSessionContext() { return null; }

            //override from javax.servlet.http.HttpSession
            @UnmodifiableView @Independent(hc = true) @Modified
            Object getValue(String name) { return null; }

            //override from javax.servlet.http.HttpSession
            @Independent @Modified
            String[] getValueNames() { return null; }

            //override from javax.servlet.http.HttpSession
            @StaticSideEffects @Modified
            void invalidate() { }
            @NotModified @GetSet("_idChanged") boolean isIdChanged() { return false; }
            //override from javax.servlet.http.HttpSession
            @Modified
            boolean isNew() { return false; }

            //override from javax.servlet.http.HttpSession
            @Modified
            void putValue(String name, @Independent(hc = true) @Modified Object value) { }

            //override from javax.servlet.http.HttpSession
            @Modified
            void removeAttribute(String name) { }

            //override from javax.servlet.http.HttpSession
            @Modified
            void removeValue(String name) { }

            //override from javax.servlet.http.HttpSession
            @Modified
            void setAttribute(String name, @Independent(hc = true) @Modified Object value) { }
            @Modified @GetSet("_idChanged") void setIdChanged(boolean changed) { }
            //override from javax.servlet.http.HttpSession
            @Modified
            void setMaxInactiveInterval(int secs) { }

            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
        }

        //public interface SessionIf implements HttpSession
        @FinalFields
        @Container
        @Independent
        class SessionIf { @Independent @NotModified AbstractSessionManager.Session getSession() { return null; } }
        AbstractSessionManager$() { }
        //override from org.eclipse.jetty.server.SessionManager
        @UnmodifiableView @StaticSideEffects @Independent @NotModified
        HttpCookie access(@Independent @Modified HttpSession session, boolean secure) { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified
        void addEventListener(@Independent(absent = true) @Modified EventListener listener) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified
        void clearEventListeners() { }

        //override from org.eclipse.jetty.server.SessionManager
        @StaticSideEffects @NotModified
        void complete(@Independent @Modified HttpSession session) { }

        //override from org.eclipse.jetty.util.component.AbstractLifeCycle
        @StaticSideEffects @Modified
        void doStart() { }

        //override from org.eclipse.jetty.util.component.AbstractLifeCycle
        @Modified
        void doStop() { }

        //override from org.eclipse.jetty.server.SessionManager
        @UnmodifiableView @NotModified
        String getClusterId(@Independent @NotModified HttpSession session) { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_httpOnly")
        boolean getHttpOnly() { return false; }

        //override from org.eclipse.jetty.server.SessionManager
        @Independent @Modified
        HttpSession getHttpSession(String nodeId) { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @Independent(absent = true) @NotModified @GetSet("_sessionIdManager")
        SessionIdManager getIdManager() { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_maxCookieAge")
        int getMaxCookieAge() { return 0; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_dftMaxIdleSecs")
        int getMaxInactiveInterval() { return 0; }
        @NotModified int getMaxSessions() { return 0; }
        //override from org.eclipse.jetty.server.SessionManager
        @Independent(absent = true) @NotModified
        SessionIdManager getMetaManager() { return null; }
        @NotModified int getMinSessions() { return 0; }
        //override from org.eclipse.jetty.server.SessionManager
        @UnmodifiableView @NotModified
        String getNodeId(@Independent @NotModified HttpSession session) { return null; }
        @NotModified @GetSet("_refreshCookieAge") int getRefreshCookieAge() { return 0; }
        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_secureCookies")
        boolean getSecureCookies() { return false; }
        @Independent(absent = true) @Modified AbstractSessionManager.Session getSession(String arg0) { return null; }
        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_sessionCookie")
        String getSessionCookie() { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @UnmodifiableView @Independent @NotModified

        HttpCookie getSessionCookie(
            @Independent @NotModified HttpSession session,
            String contextPath,
            boolean requestIsSecure) { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_sessionDomain")
        String getSessionDomain() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_sessionHandler")
        SessionHandler getSessionHandler() { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_sessionIdPathParameterName")
        String getSessionIdPathParameterName() { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_sessionIdPathParameterNamePrefix")
        String getSessionIdPathParameterNamePrefix() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified Map getSessionMap() { return null; }
        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_sessionPath")
        String getSessionPath() { return null; }
        @NotModified long getSessionTimeMax() { return 0L; }
        @NotModified double getSessionTimeMean() { return 0.0; }
        @NotModified double getSessionTimeStdDev() { return 0.0; }
        @NotModified long getSessionTimeTotal() { return 0L; }
        @NotModified int getSessions() { return 0; }
        @NotModified int getSessionsMax() { return 0; }
        @NotModified int getSessionsTotal() { return 0; }
        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_checkingRemoteSessionIdEncoding")
        boolean isCheckingRemoteSessionIdEncoding() { return false; }
        @NotModified @GetSet("_nodeIdInSessionId") boolean isNodeIdInSessionId() { return false; }
        //override from org.eclipse.jetty.server.SessionManager
        @NotModified @GetSet("_usingCookies")
        boolean isUsingCookies() { return false; }

        //override from org.eclipse.jetty.server.SessionManager
        @NotModified
        boolean isValid(@Independent @NotModified HttpSession session) { return false; }

        //override from org.eclipse.jetty.server.SessionManager
        @Independent(absent = true) @Modified
        HttpSession newHttpSession(@Independent @Modified HttpServletRequest request) { return null; }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified
        void removeEventListener(@Independent @NotModified EventListener listener) { }
        @Modified void removeSession(@Independent @Modified HttpSession session, boolean invalidate) { }
        @Modified
        void removeSession(
            @Independent(absent = true) @Modified AbstractSessionManager.Session session,
            boolean invalidate) { }
        @Modified void resetStats() { }
        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_checkingRemoteSessionIdEncoding")
        void setCheckingRemoteSessionIdEncoding(boolean remote) { }
        @Modified @GetSet("_httpOnly") void setHttpOnly(boolean httpOnly) { }
        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_sessionIdManager")
        void setIdManager(@Independent(absent = true) @Modified SessionIdManager metaManager) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified
        void setMaxCookieAge(int maxCookieAgeInSeconds) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_dftMaxIdleSecs")
        void setMaxInactiveInterval(int seconds) { }
        @Modified void setMetaManager(@Independent(absent = true) @Modified SessionIdManager metaManager) { }
        @Modified @GetSet("_nodeIdInSessionId") void setNodeIdInSessionId(boolean nodeIdInSessionId) { }
        @Modified @GetSet("_refreshCookieAge") void setRefreshCookieAge(int ageInSeconds) { }
        @Modified @GetSet("_secureCookies") void setSecureCookies(boolean secureCookies) { }
        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_sessionCookie")
        void setSessionCookie(String cookieName) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_sessionDomain")
        void setSessionDomain(String domain) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_sessionHandler")
        void setSessionHandler(@Independent(absent = true) @Modified SessionHandler sessionHandler) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified
        void setSessionIdPathParameterName(String param) { }

        //override from org.eclipse.jetty.server.SessionManager
        @Modified @GetSet("_sessionPath")
        void setSessionPath(String path) { }
        @Modified @GetSet("_usingCookies") void setUsingCookies(boolean usingCookies) { }
        @Modified void statsReset() { }
    }

    //public class HashSessionIdManager extends AbstractSessionIdManager
    @Independent(absent = true)
    class HashSessionIdManager$ {
        HashSessionIdManager$() { }
        HashSessionIdManager$(@Independent(absent = true) @NotModified Random random) { }
        //override from org.eclipse.jetty.server.SessionIdManager
        @Modified
        void addSession(@Independent(absent = true) @Modified HttpSession session) { }

        //override from org.eclipse.jetty.server.SessionIdManager
        @UnmodifiableView @NotModified
        String getClusterId(String nodeId) { return null; }

        //override from org.eclipse.jetty.server.SessionIdManager
        @UnmodifiableView @NotModified
        String getNodeId(String clusterId, @Independent @NotModified HttpServletRequest request) { return null; }

        //override from org.eclipse.jetty.server.SessionIdManager
        @NotModified
        boolean idInUse(String id) { return false; }

        //override from org.eclipse.jetty.server.SessionIdManager
        @StaticSideEffects @Modified
        void invalidateAll(String id) { }

        //override from org.eclipse.jetty.server.SessionIdManager
        @Modified
        void removeSession(@Independent @NotModified HttpSession session) { }
    }

    //public class HashSessionManager extends AbstractSessionManager
    @Independent(absent = true)
    class HashSessionManager$ {
        HashSessionManager$() { }
        //override from org.eclipse.jetty.server.session.AbstractSessionManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @StaticSideEffects @Modified
        void doStart() { }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @StaticSideEffects @Modified
        void doStop() { }
        @NotModified int getIdleSavePeriod() { return 0; }
        @NotModified int getSavePeriod() { return 0; }
        @NotModified int getScavengePeriod() { return 0; }
        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @StaticSideEffects @Independent(absent = true) @Modified
        AbstractSessionManager.Session getSession(String idInCluster) { return null; }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @UnmodifiableView @Independent(absent = true) @NotModified
        Map getSessionMap() { return null; }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @StaticSideEffects @NotModified
        int getSessions() { return 0; }
        @Independent(hc = true) @NotModified @GetSet("_storeDir") File getStoreDirectory() { return null; }
        @NotModified @GetSet("_lazyLoad") boolean isLazyLoad() { return false; }
        @StaticSideEffects @Modified void restoreSessions() { }
        @StaticSideEffects @Modified void saveSessions() { }
        @Modified void setIdleSavePeriod(int seconds) { }
        @Modified @GetSet("_lazyLoad") void setLazyLoad(boolean lazyLoad) { }
        //override from org.eclipse.jetty.server.SessionManager, org.eclipse.jetty.server.session.AbstractSessionManager
        @Modified @GetSet("_dftMaxIdleSecs")
        void setMaxInactiveInterval(int seconds) { }
        @Modified void setSavePeriod(int seconds) { }
        @Modified void setScavengePeriod(int seconds) { }
        @Modified @GetSet("_storeDir") void setStoreDirectory(@Independent(absent = true) @NotModified File dir) { }
    }

    //public class JDBCSessionIdManager extends AbstractSessionIdManager
    @Container
    @Independent(absent = true)
    class JDBCSessionIdManager$ {
        //public class DatabaseAdaptor
        @Independent
        class DatabaseAdaptor {
            @StaticSideEffects DatabaseAdaptor(@Independent @Modified DatabaseMetaData dbMeta) { }
            @UnmodifiableView @NotModified String convertIdentifier(String identifier) { return null; }
            @Independent @NotModified
            InputStream getBlobInputStream(@Independent @Modified ResultSet result, String columnName) { return null; }
            @UnmodifiableView @NotModified String getBlobType() { return null; }
            @NotModified @GetSet("_dbName") String getDBName() { return null; }
        }
        JDBCSessionIdManager$(@Independent(absent = true) @NotModified Server server) { }
        JDBCSessionIdManager$(
            @Independent(absent = true) @NotModified Server server,
            @Independent(absent = true) @NotModified Random random) { }

        //override from org.eclipse.jetty.server.SessionIdManager
        @StaticSideEffects @Modified
        void addSession(@Independent @NotModified HttpSession session) { }

        //override from org.eclipse.jetty.server.session.AbstractSessionIdManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @StaticSideEffects @Modified
        void doStart() { }

        //override from org.eclipse.jetty.server.session.AbstractSessionIdManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @Modified
        void doStop() { }
        @NotModified @GetSet("_blobType") String getBlobType() { return null; }
        //override from org.eclipse.jetty.server.SessionIdManager
        @UnmodifiableView @NotModified
        String getClusterId(String nodeId) { return null; }
        @NotModified @GetSet("_connectionUrl") String getConnectionUrl() { return null; }
        @NotModified @GetSet("_jndiName") String getDatasourceName() { return null; }
        @NotModified @GetSet("_driverClassName") String getDriverClassName() { return null; }
        //override from org.eclipse.jetty.server.SessionIdManager
        @UnmodifiableView @NotModified
        String getNodeId(String clusterId, @Independent @NotModified HttpServletRequest request) { return null; }
        @NotModified long getScavengeInterval() { return 0L; }
        //override from org.eclipse.jetty.server.SessionIdManager
        @StaticSideEffects @Modified
        boolean idInUse(String id) { return false; }

        //override from org.eclipse.jetty.server.SessionIdManager
        @StaticSideEffects @Modified
        void invalidateAll(String id) { }
        @StaticSideEffects @Modified void removeSession(String id) { }
        //override from org.eclipse.jetty.server.SessionIdManager
        @StaticSideEffects @Modified
        void removeSession(@Independent @NotModified HttpSession session) { }
        @Modified @GetSet("_blobType") void setBlobType(String name) { }
        @Modified @GetSet("_jndiName") void setDatasourceName(String jndi) { }
        @Modified void setDriverInfo(String driverClassName, String connectionUrl) { }
        @StaticSideEffects @Modified void setScavengeInterval(long sec) { }
    }

    //public class JDBCSessionManager extends AbstractSessionManager
    @Independent(absent = true)
    class JDBCSessionManager$ {
        //public class Session extends Session
        @Independent(absent = true)
        class Session {
            //override from javax.servlet.http.HttpSession, org.eclipse.jetty.server.session.AbstractSessionManager.Session
            @Modified
            void removeAttribute(String name) { }

            //override from javax.servlet.http.HttpSession, org.eclipse.jetty.server.session.AbstractSessionManager.Session
            @Modified
            void setAttribute(String name, @Independent(hc = true) @Modified Object value) { }
        }

        //public class SessionData
        @Container
        @Independent(absent = true)
        class SessionData {
            SessionData(String sessionId) { }
            SessionData(String sessionId, @Independent(absent = true) @NotModified Map<String, Object> attributes) { }
            @NotModified @GetSet("_accessed") long getAccessed() { return 0L; }
            @NotModified @GetSet("_canonicalContext") String getCanonicalContext() { return null; }
            @NotModified @GetSet("_cookieSet") long getCookieSet() { return 0L; }
            @NotModified @GetSet("_created") long getCreated() { return 0L; }
            @NotModified @GetSet("_expiryTime") long getExpiryTime() { return 0L; }
            @NotModified @GetSet("_id") String getId() { return null; }
            @NotModified @GetSet("_lastAccessed") long getLastAccessed() { return 0L; }
            @NotModified @GetSet("_lastNode") String getLastNode() { return null; }
            @NotModified @GetSet("_lastSaved") long getLastSaved() { return 0L; }
            @NotModified @GetSet("_maxIdleMs") long getMaxIdleMs() { return 0L; }
            @NotModified @GetSet("_virtualHost") String getVirtualHost() { return null; }
            @Modified @GetSet("_canonicalContext") void setCanonicalContext(String str) { }
            @Modified @GetSet("_cookieSet") void setCookieSet(long ms) { }
            @Modified @GetSet("_expiryTime") void setExpiryTime(long time) { }
            @Modified @GetSet("_lastAccessed") void setLastAccessed(long ms) { }
            @Modified @GetSet("_lastNode") void setLastNode(String node) { }
            @Modified @GetSet("_lastSaved") void setLastSaved(long time) { }
            @Modified @GetSet("_maxIdleMs") void setMaxIdleMs(long ms) { }
            @Modified @GetSet("_rowId") void setRowId(String rowId) { }
            @Modified @GetSet("_virtualHost") void setVirtualHost(String vhost) { }
            //override from java.lang.Object
            @UnmodifiableView @NotModified
            public String toString() { return null; }
        }
        JDBCSessionManager$() { }
        @NotModified void cacheInvalidate(@Independent @NotModified JDBCSessionManager.Session session) { }
        //override from org.eclipse.jetty.server.session.AbstractSessionManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @StaticSideEffects @Modified
        void doStart() { }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager, org.eclipse.jetty.util.component.AbstractLifeCycle
        @Modified
        void doStop() { }
        @NotModified @GetSet("_saveIntervalSec") long getSaveInterval() { return 0L; }
        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @StaticSideEffects @Independent(absent = true) @Modified
        JDBCSessionManager.Session getSession(String idInCluster) { return null; }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @UnmodifiableView @Independent(absent = true) @NotModified
        Map getSessionMap() { return null; }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @NotModified
        int getSessions() { return 0; }

        //override from org.eclipse.jetty.server.session.AbstractSessionManager
        @StaticSideEffects @Modified

        void removeSession(
            @Independent(absent = true) @Modified AbstractSessionManager.Session session,
            boolean invalidate) { }
        @Modified @GetSet("_saveIntervalSec") void setSaveInterval(long sec) { }
    }

    //public class SessionHandler extends ScopedHandler
    @Independent(absent = true)
    class SessionHandler$ {
        @StaticSideEffects SessionHandler$() { }
        @StaticSideEffects SessionHandler$(@Independent(absent = true) @Modified SessionManager manager) { }
        @Modified void addEventListener(@Independent @Modified EventListener listener) { }
        @Modified void clearEventListeners() { }
        //override from org.eclipse.jetty.server.handler.ScopedHandler
        @Modified

        void doHandle(
            String target,
            @Independent @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        //override from org.eclipse.jetty.server.handler.ScopedHandler
        @StaticSideEffects @Modified

        void doScope(
            String target,
            @Independent(absent = true) @Modified Request baseRequest,
            @Independent @Modified HttpServletRequest request,
            @Independent @Modified HttpServletResponse response) { }

        @Independent(absent = true) @NotModified @GetSet("_sessionManager")
        SessionManager getSessionManager() { return null; }

        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }

        @StaticSideEffects @Modified
        void setSessionManager(@Independent(absent = true) @Modified SessionManager sessionManager) { }
    }
}
