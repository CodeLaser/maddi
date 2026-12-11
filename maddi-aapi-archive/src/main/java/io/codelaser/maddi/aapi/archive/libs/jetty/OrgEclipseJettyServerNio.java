package io.codelaser.maddi.aapi.archive.libs.jetty;
import org.eclipse.jetty.io.Buffer;
import org.eclipse.jetty.io.EndPoint;
import org.eclipse.jetty.server.Request;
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
public class OrgEclipseJettyServerNio {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.nio";
    //public abstract class AbstractNIOConnector extends AbstractConnector implements NIOConnector
    @Container
    @Independent(absent = true)
    class AbstractNIOConnector$ {
        AbstractNIOConnector$() { }
        //override from org.eclipse.jetty.server.nio.NIOConnector
        @NotModified @GetSet("_useDirectBuffers")
        boolean getUseDirectBuffers() { return false; }

        //override from org.eclipse.jetty.http.HttpBuffers, org.eclipse.jetty.server.AbstractConnector
        @Independent @NotModified
        Buffer newRequestBuffer(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers, org.eclipse.jetty.server.AbstractConnector
        @Independent @NotModified
        Buffer newRequestHeader(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers, org.eclipse.jetty.server.AbstractConnector
        @Independent @NotModified
        Buffer newResponseBuffer(int size) { return null; }

        //override from org.eclipse.jetty.http.HttpBuffers, org.eclipse.jetty.server.AbstractConnector
        @Independent @NotModified
        Buffer newResponseHeader(int size) { return null; }
        @Modified @GetSet("_useDirectBuffers") void setUseDirectBuffers(boolean direct) { }
    }

    //public class BlockingChannelConnector extends AbstractNIOConnector
    @Independent(absent = true)
    class BlockingChannelConnector$ {
        BlockingChannelConnector$() { }
        //override from org.eclipse.jetty.server.AbstractConnector
        @StaticSideEffects @Modified
        void accept(int acceptorID) { }

        //override from org.eclipse.jetty.server.Connector
        @Modified
        void close() { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @Modified
        void customize(@Independent @Modified EndPoint endpoint, @Independent @Modified Request request) { }

        //override from org.eclipse.jetty.server.Connector
        @Independent(absent = true) @NotModified @GetSet("_acceptChannel")
        Object getConnection() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getLocalPort() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @Modified
        void open() { }
    }

    //public class InheritedChannelConnector extends SelectChannelConnector
    @Container
    @Independent(absent = true)
    class InheritedChannelConnector$ {
        InheritedChannelConnector$() { }
        //override from org.eclipse.jetty.server.Connector, org.eclipse.jetty.server.nio.SelectChannelConnector
        @StaticSideEffects @Modified
        void open() { }
    }

    //public interface NIOConnector
    @ImmutableContainer(hc = true)
    @Independent
    class NIOConnector$ { @NotModified boolean getUseDirectBuffers() { return false; } }

    //public class SelectChannelConnector extends AbstractNIOConnector
    @Independent(absent = true)
    class SelectChannelConnector$ {
        SelectChannelConnector$() { }
        //override from org.eclipse.jetty.server.AbstractConnector
        @StaticSideEffects @Modified
        void accept(int acceptorID) { }

        //override from org.eclipse.jetty.server.Connector
        @StaticSideEffects @Modified
        void close() { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @Modified
        void customize(@Independent @Modified EndPoint endpoint, @Independent @Modified Request request) { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.util.component.Dumpable
        @Modified
        void dump(@Independent @Modified Appendable out, String indent) { }

        //override from org.eclipse.jetty.server.Connector
        @Independent(absent = true) @NotModified @GetSet("_acceptChannel")
        Object getConnection() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified
        int getLocalPort() { return 0; }
        @NotModified @GetSet("_lowResourcesConnections") int getLowResourcesConnections() { return 0; }
        //override from org.eclipse.jetty.server.AbstractConnector
        @NotModified @GetSet("_lowResourcesMaxIdleTime")
        int getLowResourcesMaxIdleTime() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @Modified
        void open() { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @Modified
        void persist(@Independent @Modified EndPoint endpoint) { }
        @Modified @GetSet("_lowResourcesConnections") void setLowResourcesConnections(int lowResourcesConnections) { }
        //override from org.eclipse.jetty.server.AbstractConnector
        @Modified @GetSet("_lowResourceMaxIdleTime")
        void setLowResourcesMaxIdleTime(int lowResourcesMaxIdleTime) { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @Modified @GetSet("_maxIdleTime")
        void setMaxIdleTime(int maxIdleTime) { }
    }
}
