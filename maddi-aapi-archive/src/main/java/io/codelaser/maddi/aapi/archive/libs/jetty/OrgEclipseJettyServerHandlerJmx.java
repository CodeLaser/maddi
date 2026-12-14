package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.util.Map;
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
public class OrgEclipseJettyServerHandlerJmx {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.server.handler.jmx";
    //public class ContextHandlerMBean extends ObjectMBean
    @Container
    @Independent(absent = true)
    class ContextHandlerMBean$ {
        ContextHandlerMBean$(@Independent(hc = true) @NotModified Object managedObject) { }
        @Independent @NotModified Map getContextAttributes() { return null; }
        //override from org.eclipse.jetty.jmx.ObjectMBean
        @UnmodifiableView @Modified
        String getObjectNameBasis() { return null; }
        @Modified @NotModified(after = "_managed") void removeContextAttribute(String name) { }
        @Modified @NotModified(after = "_managed")
        void setContextAttribute(String name, @Independent @NotModified Object value) { }
        @Modified @NotModified(after = "_managed") void setContextAttribute(String name, String value) { }
    }
}
