package io.codelaser.maddi.aapi.archive.libs.jetty;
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
public class OrgEclipseJettyServerBio {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.bio";
    //public class SocketConnector extends AbstractConnector
    @Independent(absent = true)
    class SocketConnector$ {
        SocketConnector$() { }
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
        @Independent(absent = true) @NotModified @GetSet("_serverSocket")
        Object getConnection() { return null; }

        //override from org.eclipse.jetty.server.Connector
        @NotModified @GetSet("_localPort")
        int getLocalPort() { return 0; }

        //override from org.eclipse.jetty.server.Connector
        @Modified
        void open() { }
    }
}
