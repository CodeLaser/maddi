package io.codelaser.maddi.aapi.archive.libs.jetty;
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
public class OrgEclipseJettyWebappJmx {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.webapp.jmx";
    //public class WebAppContextMBean extends ContextHandlerMBean
    @Container
    @Independent(absent = true)
    class WebAppContextMBean$ {
        WebAppContextMBean$(@Independent(hc = true) @NotModified Object managedObject) { }
        //override from org.eclipse.jetty.jmx.ObjectMBean, org.eclipse.jetty.server.handler.jmx.ContextHandlerMBean
        @UnmodifiableView @Modified
        String getObjectNameBasis() { return null; }
    }
}
