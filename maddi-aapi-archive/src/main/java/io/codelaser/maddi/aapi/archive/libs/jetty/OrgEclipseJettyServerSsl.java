package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.net.Socket;
import java.security.cert.X509Certificate;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSession;
import org.eclipse.jetty.io.Buffers;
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
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgEclipseJettyServerSsl {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.ssl";
    //public class ServletSSL
    @ImmutableContainer(hc = true)
    @Independent
    class ServletSSL$ { ServletSSL$() { } @NotModified static int deduceKeyLength(String cipherSuite) { return 0; } }

    //public class SslCertificates
    @Immutable(hc = true)
    @Independent
    class SslCertificates$ {
        SslCertificates$() { }
        @StaticSideEffects @NotModified
        static void customize(
            @Independent @Modified SSLSession sslSession,
            @Independent @NotModified EndPoint endpoint,
            @Independent @Modified Request request) { }

        @StaticSideEffects @Independent @NotModified
        static X509Certificate[] getCertChain(@Independent @Modified SSLSession sslSession) { return null; }
    }

    //public interface SslConnector implements Connector
    @FinalFields
    @Independent(absent = true)
    class SslConnector$ {
        static final String DEFAULT_KEYSTORE = null;
        static final String DEFAULT_KEYSTORE_ALGORITHM = null;
        static final String DEFAULT_TRUSTSTORE_ALGORITHM = null;
        static final String KEYPASSWORD_PROPERTY = null;
        static final String PASSWORD_PROPERTY = null;
        @Independent(absent = true) @NotModified String[] getExcludeCipherSuites() { return null; }
        @Independent(absent = true) @NotModified String[] getIncludeCipherSuites() { return null; }
        @NotModified String getKeystore() { return null; }
        @UnmodifiableView @NotModified String getKeystoreType() { return null; }
        @NotModified boolean getNeedClientAuth() { return false; }
        @NotModified String getProtocol() { return null; }
        @NotModified String getProvider() { return null; }
        @UnmodifiableView @NotModified String getSecureRandomAlgorithm() { return null; }
        @Independent(absent = true) @Modified SSLContext getSslContext() { return null; }
        @UnmodifiableView @NotModified String getSslKeyManagerFactoryAlgorithm() { return null; }
        @UnmodifiableView @NotModified String getSslTrustManagerFactoryAlgorithm() { return null; }
        @NotModified String getTruststore() { return null; }
        @NotModified String getTruststoreType() { return null; }
        @NotModified boolean getWantClientAuth() { return false; }
        @NotModified boolean isAllowRenegotiate() { return false; }
        @Modified void setAllowRenegotiate(boolean arg0) { }
        @Modified void setExcludeCipherSuites(@Independent(absent = true) @NotModified String[] arg0) { }
        @Modified void setIncludeCipherSuites(@Independent(absent = true) @NotModified String[] arg0) { }
        @Modified void setKeyPassword(String arg0) { }
        @Modified void setKeystore(String arg0) { }
        @Modified void setKeystoreType(String arg0) { }
        @Modified void setNeedClientAuth(boolean arg0) { }
        @Modified void setPassword(String arg0) { }
        @Modified void setProtocol(String arg0) { }
        @Modified void setProvider(String arg0) { }
        @Modified void setSecureRandomAlgorithm(String arg0) { }
        @Modified void setSslContext(@Independent(absent = true) @Modified SSLContext arg0) { }
        @Modified void setSslKeyManagerFactoryAlgorithm(String arg0) { }
        @Modified void setSslTrustManagerFactoryAlgorithm(String arg0) { }
        @Modified void setTrustPassword(String arg0) { }
        @Modified void setTruststore(String arg0) { }
        @Modified void setTruststoreType(String arg0) { }
        @Modified void setWantClientAuth(boolean arg0) { }
    }

    //public class SslSelectChannelConnector extends SelectChannelConnector implements SslConnector
    @Independent(absent = true)
    class SslSelectChannelConnector$ {
        SslSelectChannelConnector$() { }
        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector, org.eclipse.jetty.server.nio.SelectChannelConnector
        @StaticSideEffects @Modified
        void customize(@Independent @Modified EndPoint endpoint, @Independent @Modified Request request) { }
        @UnmodifiableView @NotModified String getAlgorithm() { return null; }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Independent(absent = true) @NotModified @GetSet("_excludeCipherSuites")
        String[] getExcludeCipherSuites() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Independent(absent = true) @NotModified @GetSet("_includeCipherSuites")
        String[] getIncludeCipherSuites() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_keystorePath")
        String getKeystore() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getKeystoreType() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_needClientAuth")
        boolean getNeedClientAuth() { return false; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_protocol")
        String getProtocol() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_provider")
        String getProvider() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSecureRandomAlgorithm() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_sslBuffers") Buffers getSslBuffers() { return null; }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Independent(absent = true) @Modified
        SSLContext getSslContext() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSslKeyManagerFactoryAlgorithm() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSslTrustManagerFactoryAlgorithm() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_truststorePath")
        String getTruststore() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_truststoreType")
        String getTruststoreType() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_wantClientAuth")
        boolean getWantClientAuth() { return false; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_allowRenegotiate")
        boolean isAllowRenegotiate() { return false; }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @NotModified
        boolean isConfidential(@Independent @Modified Request request) { return false; }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @NotModified
        boolean isIntegral(@Independent @Modified Request request) { return false; }
        @Modified void setAlgorithm(String algorithm) { }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_allowRenegotiate")
        void setAllowRenegotiate(boolean allowRenegotiate) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_excludeCipherSuites")
        void setExcludeCipherSuites(@Independent(absent = true) @NotModified String[] cipherSuites) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_includeCipherSuites")
        void setIncludeCipherSuites(@Independent(absent = true) @NotModified String[] cipherSuites) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setKeyPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_keystorePath")
        void setKeystore(String keystore) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_keystoreType")
        void setKeystoreType(String keystoreType) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_needClientAuth")
        void setNeedClientAuth(boolean needClientAuth) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_protocol")
        void setProtocol(String protocol) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_provider")
        void setProvider(String provider) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_secureRandomAlgorithm")
        void setSecureRandomAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_context")
        void setSslContext(@Independent(absent = true) @Modified SSLContext sslContext) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_sslKeyManagerFactoryAlgorithm")
        void setSslKeyManagerFactoryAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_sslTrustManagerFactoryAlgorithm")
        void setSslTrustManagerFactoryAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setTrustPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_truststorePath")
        void setTruststore(String truststore) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_truststoreType")
        void setTruststoreType(String truststoreType) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_wantClientAuth")
        void setWantClientAuth(boolean wantClientAuth) { }
    }

    //public class SslSocketConnector extends SocketConnector implements SslConnector
    @Independent(absent = true)
    class SslSocketConnector$ {
        //public class SslConnectorEndPoint extends ConnectorEndPoint
        @Independent(absent = true)
        class SslConnectorEndPoint {
            SslConnectorEndPoint(@Independent(absent = true) @Modified Socket socket) { }
            //override from java.lang.Runnable, org.eclipse.jetty.server.bio.SocketConnector.ConnectorEndPoint
            @StaticSideEffects @Modified
            void run() { }

            //override from org.eclipse.jetty.io.EndPoint, org.eclipse.jetty.io.bio.SocketEndPoint, org.eclipse.jetty.io.bio.StreamEndPoint
            @Modified
            void shutdownOutput() { }
        }
        SslSocketConnector$() { }
        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.bio.SocketConnector
        @StaticSideEffects @Modified
        void accept(int acceptorID) { }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector, org.eclipse.jetty.server.bio.SocketConnector
        @StaticSideEffects @Modified
        void customize(@Independent @Modified EndPoint endpoint, @Independent @Modified Request request) { }
        @NotModified String getAlgorithm() { return null; }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Independent(absent = true) @NotModified @GetSet("_excludeCipherSuites")
        String[] getExcludeCipherSuites() { return null; }
        @NotModified @GetSet("_handshakeTimeout") int getHandshakeTimeout() { return 0; }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Independent(absent = true) @NotModified @GetSet("_includeCipherSuites")
        String[] getIncludeCipherSuites() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_keystorePath")
        String getKeystore() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getKeystoreType() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_needClientAuth")
        boolean getNeedClientAuth() { return false; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_protocol")
        String getProtocol() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_provider")
        String getProvider() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSecureRandomAlgorithm() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Independent(absent = true) @Modified
        SSLContext getSslContext() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSslKeyManagerFactoryAlgorithm() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @UnmodifiableView @NotModified
        String getSslTrustManagerFactoryAlgorithm() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_truststorePath")
        String getTruststore() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_truststoreType")
        String getTruststoreType() { return null; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_wantClientAuth")
        boolean getWantClientAuth() { return false; }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @NotModified @GetSet("_allowRenegotiate")
        boolean isAllowRenegotiate() { return false; }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @NotModified
        boolean isConfidential(@Independent @Modified Request request) { return false; }

        //override from org.eclipse.jetty.server.AbstractConnector, org.eclipse.jetty.server.Connector
        @StaticSideEffects @NotModified
        boolean isIntegral(@Independent @Modified Request request) { return false; }
        @NotModified void setAlgorithm(String algorithm) { }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_allowRenegotiate")
        void setAllowRenegotiate(boolean allowRenegotiate) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_excludeCipherSuites")
        void setExcludeCipherSuites(@Independent(absent = true) @NotModified String[] cipherSuites) { }
        @Modified @GetSet("_handshakeTimeout") void setHandshakeTimeout(int msec) { }
        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_includeCipherSuites")
        void setIncludeCipherSuites(@Independent(absent = true) @NotModified String[] cipherSuites) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setKeyPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_keystorePath")
        void setKeystore(String keystore) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_keystoreType")
        void setKeystoreType(String keystoreType) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_needClientAuth")
        void setNeedClientAuth(boolean needClientAuth) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_protocol")
        void setProtocol(String protocol) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_provider")
        void setProvider(String _provider) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_secureRandomAlgorithm")
        void setSecureRandomAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_context")
        void setSslContext(@Independent(absent = true) @Modified SSLContext sslContext) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_sslKeyManagerFactoryAlgorithm")
        void setSslKeyManagerFactoryAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_sslTrustManagerFactoryAlgorithm")
        void setSslTrustManagerFactoryAlgorithm(String algorithm) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @StaticSideEffects @Modified
        void setTrustPassword(String password) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_truststorePath")
        void setTruststore(String truststore) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_truststoreType")
        void setTruststoreType(String truststoreType) { }

        //override from org.eclipse.jetty.server.ssl.SslConnector
        @Modified @GetSet("_wantClientAuth")
        void setWantClientAuth(boolean wantClientAuth) { }
    }
}
