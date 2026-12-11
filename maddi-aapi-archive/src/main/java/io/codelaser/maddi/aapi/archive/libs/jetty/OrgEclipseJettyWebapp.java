package io.codelaser.maddi.aapi.archive.libs.jetty;
import java.io.File;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.security.CodeSource;
import java.security.PermissionCollection;
import java.util.*;
import java.util.jar.JarEntry;
import java.util.regex.Pattern;
import javax.servlet.ServletContextEvent;
import org.eclipse.jetty.security.SecurityHandler;
import org.eclipse.jetty.server.HandlerContainer;
import org.eclipse.jetty.server.Server;
import org.eclipse.jetty.server.handler.ErrorHandler;
import org.eclipse.jetty.server.session.SessionHandler;
import org.eclipse.jetty.servlet.ServletHandler;
import org.eclipse.jetty.util.resource.Resource;
import org.eclipse.jetty.webapp.*;
import org.eclipse.jetty.xml.XmlParser;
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
public class OrgEclipseJettyWebapp {
    public static final String PACKAGE_NAME = "org.eclipse.jetty.webapp";
    //public class AbstractConfiguration implements Configuration
    @Immutable(hc = true)
    @Independent
    class AbstractConfiguration$ {
        AbstractConfiguration$() { }
        //override from org.eclipse.jetty.webapp.Configuration
        @NotModified

        void cloneConfigure(
            @Independent @NotModified WebAppContext template,
            @Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.Configuration
        @NotModified
        void configure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.Configuration
        @Modified
        void deconfigure(@Independent(absent = true) @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.Configuration
        @NotModified
        void destroy(@Independent @NotModified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.Configuration
        @NotModified
        void postConfigure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.Configuration
        @Modified
        void preConfigure(@Independent(absent = true) @Modified WebAppContext context) { }
    }

    //public class ClasspathPattern
    @FinalFields
    @Container
    @Independent
    class ClasspathPattern$ {
        ClasspathPattern$() { }
        ClasspathPattern$(String pattern) { }
        ClasspathPattern$(@Independent @NotModified String[] patterns) { }
        @Modified void addPattern(String pattern) { }
        @Independent @NotModified String[] getPatterns() { return null; }
        @NotModified boolean match(String name) { return false; }
        @Modified void setPattern(String pattern) { }
    }

    //public class CloneConfiguration extends AbstractConfiguration
    @FinalFields
    @Independent(absent = true)
    class CloneConfiguration$ {
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void configure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @Modified
        void deconfigure(@Independent @Modified WebAppContext context) { }
    }

    //public interface Configuration
    @FinalFields
    @Independent(absent = true)
    class Configuration$ {
        @NotModified
        void cloneConfigure(@Independent @NotModified WebAppContext arg0, @Independent @Modified WebAppContext arg1) { }
        @NotModified void configure(@Independent @Modified WebAppContext arg0) { }
        @Modified void deconfigure(@Independent(absent = true) @Modified WebAppContext arg0) { }
        @NotModified void destroy(@Independent @NotModified WebAppContext arg0) { }
        @NotModified void postConfigure(@Independent @Modified WebAppContext arg0) { }
        @Modified void preConfigure(@Independent(absent = true) @Modified WebAppContext arg0) { }
    }

    //public class DefaultsDescriptor extends WebDescriptor
    @Container
    @Independent(absent = true)
    class DefaultsDescriptor$ { DefaultsDescriptor$(@Independent(absent = true) @NotModified Resource xml) { } }

    //public abstract class Descriptor
    @Independent(absent = true)
    class Descriptor$ {
        Descriptor$(@Independent(absent = true) @Modified Resource xml) { }
        @Modified void ensureParser() { }
        @Independent(absent = true) @NotModified @GetSet("_xml") Resource getResource() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_root") XmlParser.Node getRoot() { return null; }
        @Independent @NotModified XmlParser newParser() { return null; }
        @StaticSideEffects @Modified void parse() { }
        @Modified @GetSet("_validating") void setValidating(boolean validating) { }
    }

    //public interface DescriptorProcessor
    @FinalFields
    @Container
    @Independent
    class DescriptorProcessor$ {
        @Modified void process(@Independent @Modified WebAppContext arg0, @Independent @Modified Descriptor arg1) { }
    }

    //public abstract class DiscoveredAnnotation
    @Container
    @Independent(absent = true)
    class DiscoveredAnnotation$ {
        DiscoveredAnnotation$(@Independent(absent = true) @NotModified WebAppContext context, String className) { }
        @Modified void apply() { }
        @UnmodifiableView @StaticSideEffects @Modified Class getTargetClass() { return null; }
    }

    //public class FragmentConfiguration extends AbstractConfiguration
    @Immutable(hc = true)
    @Independent
    class FragmentConfiguration$ {
        static final String FRAGMENT_RESOURCES = null;
        FragmentConfiguration$() { }
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void configure(@Independent @Modified WebAppContext context) { }

        @StaticSideEffects @NotModified
        void findWebFragments(@Independent @NotModified WebAppContext context, @Independent @Modified MetaData metaData) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void postConfigure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void preConfigure(@Independent @Modified WebAppContext context) { }
    }

    //public class FragmentDescriptor extends WebDescriptor
    @Container
    @Independent(absent = true)
    class FragmentDescriptor$ {
        static final String NAMELESS = null;
        //public enum OtherType extends Enum<OtherType>
        @ImmutableContainer
        class OtherType {
            @Independent @NotModified static final FragmentDescriptor.OtherType After = null;
            @Independent @NotModified static final FragmentDescriptor.OtherType Before = null;
            @Independent @NotModified static final FragmentDescriptor.OtherType None = null;
        }
        FragmentDescriptor$(@Independent(absent = true) @NotModified Resource xml) { }
        @UnmodifiableView @Independent(absent = true) @NotModified List<String> getAfters() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List<String> getBefores() { return null; }
        @NotModified @GetSet("_name") String getName() { return null; }
        //override from org.eclipse.jetty.webapp.WebDescriptor
        @Independent @NotModified @GetSet("_ordering")
        List<String> getOrdering() { return null; }
        @Independent @NotModified @GetSet("_otherType") FragmentDescriptor.OtherType getOtherType() { return null; }
        //override from org.eclipse.jetty.webapp.Descriptor, org.eclipse.jetty.webapp.WebDescriptor
        @StaticSideEffects @Modified
        void parse() { }
        @Modified void processAfters(@Independent @NotModified XmlParser.Node ordering) { }
        @Modified void processBefores(@Independent @NotModified XmlParser.Node ordering) { }
        @Modified void processName() { }
        //override from org.eclipse.jetty.webapp.WebDescriptor
        @Modified
        void processOrdering() { }
    }

    //public abstract class IterativeDescriptorProcessor implements DescriptorProcessor
    @Container
    @Independent(absent = true)
    class IterativeDescriptorProcessor$ {
        @Independent(absent = true) @NotModified static final Class<?>[] __signature = null;
        IterativeDescriptorProcessor$() { }
        @NotModified
        void end(@Independent @NotModified WebAppContext arg0, @Independent @NotModified Descriptor arg1) { }

        //override from org.eclipse.jetty.webapp.DescriptorProcessor
        @Modified
        void process(@Independent @Modified WebAppContext context, @Independent @Modified Descriptor descriptor) { }
        @Modified void registerVisitor(String nodeName, @Independent(absent = true) @NotModified Method m) { }
        @NotModified
        void start(@Independent @NotModified WebAppContext arg0, @Independent @NotModified Descriptor arg1) { }
    }

    //public abstract class JarScanner extends PatternMatcher
    @ImmutableContainer(hc = true)
    @Independent
    class JarScanner$ {
        JarScanner$() { }
        //override from org.eclipse.jetty.util.PatternMatcher
        @StaticSideEffects @NotModified
        void matched(@Independent @NotModified URI uri) { }
        @NotModified void processEntry(@Independent @NotModified URI arg0, @Independent @NotModified JarEntry arg1) { }
        @NotModified
        void scan(
            @Independent @NotModified Pattern pattern,
            @Independent @NotModified ClassLoader loader,
            boolean isNullInclusive,
            boolean visitParent) { }

        @NotModified
        void scan(
            @Independent @NotModified Pattern pattern,
            @Independent @NotModified URI[] uris,
            boolean isNullInclusive) { }
    }

    //public class JettyWebXmlConfiguration extends AbstractConfiguration
    @Immutable(hc = true)
    @Independent
    class JettyWebXmlConfiguration$ {
        static final String PROPERTY_THIS_WEB_INF_URL = null;
        JettyWebXmlConfiguration$() { }
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void configure(@Independent @Modified WebAppContext context) { }
    }

    //public class MetaData
    @Independent(absent = true)
    class MetaData$ {
        static final String ORDERED_LIBS = null;
        //public enum Origin extends Enum<Origin>
        @ImmutableContainer
        class Origin {
            @Independent @NotModified static final MetaData.Origin Annotation = null;
            @Independent @NotModified static final MetaData.Origin NotSet = null;
            @Independent @NotModified static final MetaData.Origin WebDefaults = null;
            @Independent @NotModified static final MetaData.Origin WebFragment = null;
            @Independent @NotModified static final MetaData.Origin WebOverride = null;
            @Independent @NotModified static final MetaData.Origin WebXml = null;
        }

        //public static class OriginInfo
        @Container
        @Independent(absent = true)
        class OriginInfo {
            OriginInfo(String n) { }
            OriginInfo(String n, @Independent(absent = true) @NotModified Descriptor d) { }
            OriginInfo(String n, @Independent @NotModified MetaData.Origin o) { }
            @Independent(absent = true) @NotModified @GetSet("descriptor") Descriptor getDescriptor() { return null; }
            @NotModified @GetSet("name") String getName() { return null; }
            @Independent @NotModified @GetSet("origin") MetaData.Origin getOriginType() { return null; }
        }
        MetaData$() { }
        @Modified void addContainerJar(@Independent(absent = true) @NotModified Resource jar) { }
        @Modified void addDescriptorProcessor(@Independent(absent = true) @NotModified DescriptorProcessor p) { }
        @Modified
        void addDiscoveredAnnotations(@Independent(absent = true) @NotModified List<DiscoveredAnnotation> annotations) { }

        @Modified
        void addDiscoveredAnnotations(
            @Independent(absent = true) @NotModified Resource resource,
            @Independent(hc = true) @NotModified List<DiscoveredAnnotation> annotations) { }

        @StaticSideEffects @Modified
        void addFragment(
            @Independent(absent = true) @NotModified Resource jarResource,
            @Independent(absent = true) @NotModified Resource xmlResource) { }
        @StaticSideEffects @Modified void addOverride(@Independent @NotModified Resource override) { }
        @Modified void addWebInfJar(@Independent(absent = true) @NotModified Resource newResource) { }
        @Modified void clear() { }
        @Independent(absent = true) @NotModified FragmentDescriptor getFragment(String name) { return null; }
        @Independent(absent = true) @NotModified
        FragmentDescriptor getFragment(@Independent @NotModified Resource jar) { return null; }

        @Independent(absent = true) @NotModified @GetSet("_webFragmentRoots")
        List<FragmentDescriptor> getFragments() { return null; }
        @Independent(absent = true) @NotModified Resource getJarForFragment(String name) { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified
        Map<String, FragmentDescriptor> getNamedFragments() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_orderedContainerJars")
        List<Resource> getOrderedContainerJars() { return null; }
        @Independent(absent = true) @NotModified List<FragmentDescriptor> getOrderedFragments() { return null; }
        @Independent(absent = true) @NotModified List<Resource> getOrderedWebInfJars() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_ordering") Ordering getOrdering() { return null; }
        @UnmodifiableView @Independent @NotModified MetaData.Origin getOrigin(String name) { return null; }
        @Independent(absent = true) @NotModified Descriptor getOriginDescriptor(String name) { return null; }
        @Independent(absent = true) @NotModified @GetSet("_webOverrideRoots")
        List<WebDescriptor> getOverrideWebs() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_webDefaultsRoot")
        WebDescriptor getWebDefault() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified List<Resource> getWebInfJars() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_webXmlRoot") WebDescriptor getWebXml() { return null; }
        @NotModified @GetSet("allowDuplicateFragmentNames") boolean isAllowDuplicateFragmentNames() { return false; }
        @NotModified boolean isDistributable() { return false; }
        @NotModified @GetSet("_metaDataComplete") boolean isMetaDataComplete() { return false; }
        @Modified void orderFragments() { }
        @StaticSideEffects @Modified void resolve(@Independent @Modified WebAppContext context) { }
        @Modified @GetSet("allowDuplicateFragmentNames")
        void setAllowDuplicateFragmentNames(boolean allowDuplicateFragmentNames) { }

        @StaticSideEffects @Modified
        void setDefaults(@Independent(absent = true) @NotModified Resource webDefaults) { }
        @Modified @GetSet("_ordering") void setOrdering(@Independent(absent = true) @Modified Ordering o) { }
        @Modified void setOrigin(String name) { }
        @Modified void setOrigin(String name, @Independent(absent = true) @NotModified Descriptor d) { }
        @StaticSideEffects @Modified void setWebXml(@Independent(absent = true) @NotModified Resource webXml) { }
    }

    //public class MetaInfConfiguration extends AbstractConfiguration
    @Immutable(hc = true)
    @Independent
    class MetaInfConfiguration$ {
        static final String METAINF_FRAGMENTS = null;
        static final String METAINF_RESOURCES = null;
        static final String METAINF_TLDS = null;
        MetaInfConfiguration$() { }
        @StaticSideEffects @NotModified
        void addResource(
            @Independent @Modified WebAppContext context,
            String attribute,
            @Independent @NotModified Resource jar) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void postConfigure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void preConfigure(@Independent @Modified WebAppContext context) { }
    }

    //public interface Ordering
    @FinalFields
    @Container
    @Independent(absent = true)
    class Ordering$ {
        //static class AbsoluteOrdering implements Ordering
        @Container
        @Independent(absent = true)
        class AbsoluteOrdering {
            static final String OTHER = null;
            AbsoluteOrdering(@Independent(absent = true) @NotModified MetaData metaData) { }
            @Modified void add(String name) { }
            @Modified void addOthers() { }
            //override from org.eclipse.jetty.webapp.Ordering
            @NotModified @GetSet("_hasOther")
            boolean hasOther() { return false; }

            //override from org.eclipse.jetty.webapp.Ordering
            @NotModified
            boolean isAbsolute() { return false; }

            //override from org.eclipse.jetty.webapp.Ordering
            @Independent(absent = true) @NotModified
            List<Resource> order(@Independent(hcReturnValue = true) @NotModified List<Resource> jars) { return null; }
        }

        //static class RelativeOrdering implements Ordering
        @Independent(absent = true)
        class RelativeOrdering {
            RelativeOrdering(@Independent(absent = true) @Modified MetaData metaData) { }
            @Modified void addAfterOthers(@Independent(absent = true) @NotModified Resource r) { }
            @Modified void addBeforeOthers(@Independent(absent = true) @NotModified Resource r) { }
            @Modified void addNoOthers(@Independent(absent = true) @NotModified Resource r) { }
            //override from org.eclipse.jetty.webapp.Ordering
            @NotModified
            boolean hasOther() { return false; }

            //override from org.eclipse.jetty.webapp.Ordering
            @NotModified
            boolean isAbsolute() { return false; }

            //override from org.eclipse.jetty.webapp.Ordering
            @Independent(absent = true) @Modified
            List<Resource> order(@Independent(hcReturnValue = true) @NotModified List<Resource> jars) { return null; }
        }
        @NotModified boolean hasOther() { return false; }
        @NotModified boolean isAbsolute() { return false; }
        @Independent(absent = true) @Modified
        List<Resource> order(@Independent(hcReturnValue = true) @NotModified List<Resource> arg0) { return null; }
    }

    //public class OverrideDescriptor extends WebDescriptor
    @Container
    @Independent(absent = true)
    class OverrideDescriptor$ { OverrideDescriptor$(@Independent(absent = true) @NotModified Resource xml) { } }

    //public class StandardDescriptorProcessor extends IterativeDescriptorProcessor
    @Independent(absent = true)
    class StandardDescriptorProcessor$ {
        static final String STANDARD_PROCESSOR = null;
        StandardDescriptorProcessor$() { }
        //override from org.eclipse.jetty.webapp.IterativeDescriptorProcessor
        @NotModified
        void end(@Independent @NotModified WebAppContext context, @Independent @NotModified Descriptor descriptor) { }

        //override from org.eclipse.jetty.webapp.IterativeDescriptorProcessor
        @NotModified
        void start(@Independent @NotModified WebAppContext context, @Independent @NotModified Descriptor descriptor) { }

        @StaticSideEffects @NotModified
        void visitContextParam(
            @Independent @Modified WebAppContext context,
            @Independent @NotModified Descriptor descriptor,
            @Independent @NotModified XmlParser.Node node) { }
    }

    //public class TagLibConfiguration extends AbstractConfiguration
    @Immutable(hc = true)
    @Independent
    class TagLibConfiguration$ {
        static final String TLD_RESOURCES = null;
        //public class TagLibListener implements ServletContextListener
        @Independent(absent = true)
        class TagLibListener {
            TagLibListener(@Independent(absent = true) @Modified WebAppContext context) { }
            //override from javax.servlet.ServletContextListener
            @Modified
            void contextDestroyed(@Independent(absent = true) @Modified ServletContextEvent sce) { }

            //override from javax.servlet.ServletContextListener
            @StaticSideEffects @Modified
            void contextInitialized(@Independent(absent = true) @Modified ServletContextEvent sce) { }
        }

        //public static class TldDescriptor extends Descriptor
        @Container
        @Independent(absent = true)
        class TldDescriptor {
            TldDescriptor(@Independent(absent = true) @NotModified Resource xml) { }
            //override from org.eclipse.jetty.webapp.Descriptor
            @StaticSideEffects @Modified
            void ensureParser() { }

            //override from org.eclipse.jetty.webapp.Descriptor
            @StaticSideEffects @Independent @NotModified
            XmlParser newParser() { return null; }

            //override from org.eclipse.jetty.webapp.Descriptor
            @StaticSideEffects @Modified
            void parse() { }
        }

        //public class TldProcessor extends IterativeDescriptorProcessor
        @Container
        @Independent(absent = true)
        class TldProcessor {
            static final String TAGLIB_PROCESSOR = null;
            TldProcessor() { }
            //override from org.eclipse.jetty.webapp.IterativeDescriptorProcessor
            @NotModified
            void end(@Independent @NotModified WebAppContext context, @Independent @NotModified Descriptor descriptor) { }

            @Independent(absent = true) @NotModified @GetSet("_listeners")
            List<EventListener> getListeners() { return null; }

            //override from org.eclipse.jetty.webapp.IterativeDescriptorProcessor
            @NotModified
            void start(@Independent @NotModified WebAppContext context, @Independent @NotModified Descriptor descriptor) { }

            @StaticSideEffects @Modified
            void visitListener(
                @Independent @NotModified WebAppContext context,
                @Independent @NotModified Descriptor descriptor,
                @Independent @NotModified XmlParser.Node node) { }
        }
        TagLibConfiguration$() { }
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified

        void cloneConfigure(
            @Independent @NotModified WebAppContext template,
            @Independent @NotModified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void configure(@Independent @NotModified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void deconfigure(@Independent @NotModified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void postConfigure(@Independent @NotModified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @NotModified
        void preConfigure(@Independent @Modified WebAppContext context) { }
    }

    //public class WebAppClassLoader extends URLClassLoader
    @Independent(absent = true)
    class WebAppClassLoader$ {
        //public interface Context
        @FinalFields
        @Container
        @Independent(absent = true)
        class Context {
            @NotModified String getExtraClasspath() { return null; }
            @Independent(absent = true) @NotModified PermissionCollection getPermissions() { return null; }
            @NotModified boolean isParentLoaderPriority() { return false; }
            @Modified boolean isServerClass(String arg0) { return false; }
            @Modified boolean isSystemClass(String arg0) { return false; }
            @Independent(absent = true) @Modified Resource newResource(String arg0) { return null; }
        }

        @StaticSideEffects
        WebAppClassLoader$(
            @Independent(absent = true) @Modified ClassLoader parent,
            @Independent(absent = true) @Modified WebAppClassLoader.Context context) { }

        @StaticSideEffects
        WebAppClassLoader$(@Independent(absent = true) @Modified WebAppClassLoader.Context context) { }
        @StaticSideEffects @Modified void addClassPath(String classPath) { }
        @StaticSideEffects @Modified void addClassPath(@Independent @NotModified Resource resource) { }
        @StaticSideEffects @Modified void addJars(@Independent @Modified Resource lib) { }
        @Independent(absent = true) @NotModified @GetSet("_context")
        WebAppClassLoader.Context getContext() { return null; }

        //override from java.lang.ClassLoader
        @NotModified @GetSet("_name")
        String getName() { return null; }

        //override from java.net.URLClassLoader, java.security.SecureClassLoader
        @Independent(absent = true) @NotModified
        PermissionCollection getPermissions(@Independent(absent = true) @Modified CodeSource cs) { return null; }

        //override from java.lang.ClassLoader
        @UnmodifiableView @StaticSideEffects @Independent @Modified
        URL getResource(String name) { return null; }

        //override from java.lang.ClassLoader
        @Independent @Modified
        Enumeration<URL> getResources(String name) { return null; }

        //override from java.lang.ClassLoader
        @UnmodifiableView @StaticSideEffects @Modified
        Class<?> loadClass(String name) { return null; }
        @Modified @GetSet("_name") void setName(String name) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class WebAppContext extends ServletContextHandler implements WebAppClassLoader.Context
    @Independent(absent = true)
    class WebAppContext$ {
        static final String BASETEMPDIR = null;
        static final String ERROR_PAGE = null;
        static final String SERVER_CONFIG = null;
        static final String SERVER_SRV_CLASSES = null;
        static final String SERVER_SYS_CLASSES = null;
        static final String TEMPDIR = null;
        static final String WEB_DEFAULTS_XML = null;
        @Independent(absent = true) @NotModified static final String[] __dftServerClasses = null;
        @Independent(absent = true) @NotModified static final String[] __dftSystemClasses = null;
        //public class Context extends Context
        @FinalFields
        @Container
        @Independent
        class Context {
            Context() { }
            //override from javax.servlet.ServletContext, org.eclipse.jetty.server.handler.ContextHandler.Context
            @UnmodifiableView @StaticSideEffects @Independent @NotModified
            URL getResource(String path) { return null; }
        }
        @StaticSideEffects WebAppContext$() { }
        @StaticSideEffects WebAppContext$(String webApp, String contextPath) { }
        @StaticSideEffects
        WebAppContext$(@Independent(absent = true) @Modified HandlerContainer parent, String webApp, String contextPath) { }

        @StaticSideEffects
        WebAppContext$(
            @Independent(absent = true) @Modified SessionHandler sessionHandler,
            @Independent(absent = true) @NotModified SecurityHandler securityHandler,
            @Independent(absent = true) @Modified ServletHandler servletHandler,
            @Independent(absent = true) @Modified ErrorHandler errorHandler) { }

        //override from org.eclipse.jetty.server.handler.ContextHandler
        @Modified
        void addEventListener(@Independent(absent = true) @NotModified EventListener listener) { }
        @Modified void addOverrideDescriptor(String overrideDescriptor) { }
        @Modified void addServerClass(String classname) { }
        @Modified void addSystemClass(String classname) { }
        @Modified void configure() { }
        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.util.component.AggregateLifeCycle, org.eclipse.jetty.util.component.Destroyable
        @Modified
        void destroy() { }

        @Independent(absent = true) @NotModified @GetSet("_configurationClasses")
        String[] getConfigurationClasses() { return null; }

        @Independent(absent = true) @NotModified @GetSet("_configurations")
        Configuration[] getConfigurations() { return null; }
        @Independent @NotModified static WebAppContext getCurrentWebAppContext() { return null; }
        @Independent(absent = true) @NotModified String[] getDefaultConfigurationClasses() { return null; }
        @NotModified @GetSet("_defaultsDescriptor") String getDefaultsDescriptor() { return null; }
        @NotModified @GetSet("_descriptor") String getDescriptor() { return null; }
        //override from org.eclipse.jetty.webapp.WebAppClassLoader.Context
        @NotModified @GetSet("_extraClasspath")
        String getExtraClasspath() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_metadata") MetaData getMetaData() { return null; }
        @UnmodifiableView @NotModified String getOverrideDescriptor() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified
        List<String> getOverrideDescriptors() { return null; }

        //override from org.eclipse.jetty.webapp.WebAppClassLoader.Context
        @Independent(absent = true) @NotModified @GetSet("_permissions")
        PermissionCollection getPermissions() { return null; }

        //override from org.eclipse.jetty.server.handler.ContextHandler
        @StaticSideEffects @Independent(absent = true) @NotModified
        Resource getResource(String uriInContext) { return null; }
        @UnmodifiableView @NotModified String getResourceAlias(String alias) { return null; }
        @Independent(absent = true) @NotModified Map getResourceAliases() { return null; }
        @Independent @Modified String[] getServerClasses() { return null; }
        @Independent @Modified String[] getSystemClasses() { return null; }
        @Independent(hc = true) @NotModified @GetSet("_tmpDir") File getTempDirectory() { return null; }
        @Independent(absent = true) @NotModified @GetSet("_unavailableException")
        Throwable getUnavailableException() { return null; }
        @UnmodifiableView @Modified String getWar() { return null; }
        @Independent @NotModified Resource getWebInf() { return null; }
        @NotModified @GetSet("_allowDuplicateFragmentNames") boolean isAllowDuplicateFragmentNames() { return false; }
        @NotModified @GetSet("_configurationDiscovered") boolean isConfigurationDiscovered() { return false; }
        @NotModified @GetSet("_copyDir") boolean isCopyWebDir() { return false; }
        @NotModified @GetSet("_copyWebInf") boolean isCopyWebInf() { return false; }
        @NotModified @GetSet("_distributable") boolean isDistributable() { return false; }
        @NotModified @GetSet("_extractWAR") boolean isExtractWAR() { return false; }
        @NotModified @GetSet("_logUrlOnStart") boolean isLogUrlOnStart() { return false; }
        //override from org.eclipse.jetty.webapp.WebAppClassLoader.Context
        @NotModified @GetSet("_parentLoaderPriority")
        boolean isParentLoaderPriority() { return false; }

        //override from org.eclipse.jetty.webapp.WebAppClassLoader.Context
        @Modified
        boolean isServerClass(String name) { return false; }

        //override from org.eclipse.jetty.webapp.WebAppClassLoader.Context
        @Modified
        boolean isSystemClass(String name) { return false; }
        @Modified void postConfigure() { }
        @StaticSideEffects @Modified void preConfigure() { }
        @UnmodifiableView @Modified String removeResourceAlias(String alias) { return null; }
        @Modified @GetSet("_allowDuplicateFragmentNames")
        void setAllowDuplicateFragmentNames(boolean allowDuplicateFragmentNames) { }

        //override from org.eclipse.jetty.server.handler.ContextHandler
        @Modified @GetSet("_classLoader")
        void setClassLoader(@Independent(absent = true) @Modified ClassLoader classLoader) { }
        @Modified void setConfigurationClasses(@Independent @NotModified String[] configurations) { }
        @Modified @GetSet("_configurationDiscovered") void setConfigurationDiscovered(boolean discovered) { }
        @Modified void setConfigurations(@Independent(absent = true) @NotModified Configuration[] configurations) { }
        @Modified @GetSet("_copyDir") void setCopyWebDir(boolean copy) { }
        @Modified @GetSet("_copyWebInf") void setCopyWebInf(boolean copyWebInf) { }
        @Modified @GetSet("_defaultsDescriptor") void setDefaultsDescriptor(String defaultsDescriptor) { }
        @Modified @GetSet("_descriptor") void setDescriptor(String descriptor) { }
        //override from org.eclipse.jetty.server.handler.ContextHandler
        @Modified @GetSet("_displayName")
        void setDisplayName(String servletContextName) { }
        @Modified @GetSet("_distributable") void setDistributable(boolean distributable) { }
        //override from org.eclipse.jetty.server.handler.ContextHandler
        @Modified
        void setEventListeners(@Independent(absent = true) @Modified EventListener[] eventListeners) { }
        @Modified @GetSet("_extraClasspath") void setExtraClasspath(String extraClasspath) { }
        @Modified @GetSet("_extractWAR") void setExtractWAR(boolean extractWAR) { }
        @Modified @GetSet("_logUrlOnStart") void setLogUrlOnStart(boolean logOnStart) { }
        @Modified void setOverrideDescriptor(String overrideDescriptor) { }
        @Modified void setOverrideDescriptors(@Independent @NotModified List<String> overrideDescriptors) { }
        @Modified @GetSet("_parentLoaderPriority") void setParentLoaderPriority(boolean java2compliant) { }
        @Modified @GetSet("_permissions")
        void setPermissions(@Independent(absent = true) @NotModified PermissionCollection permissions) { }
        @Modified void setResourceAlias(String alias, String uri) { }
        @Modified @GetSet("_resourceAliases")
        void setResourceAliases(@Independent(absent = true) @Modified Map map) { }

        //override from org.eclipse.jetty.server.Handler, org.eclipse.jetty.server.handler.AbstractHandler, org.eclipse.jetty.server.handler.ContextHandler, org.eclipse.jetty.server.handler.HandlerWrapper
        @StaticSideEffects @Modified
        void setServer(@Independent(absent = true) @Modified Server server) { }
        @Modified void setServerClasses(@Independent @NotModified String[] serverClasses) { }
        @Modified void setSystemClasses(@Independent @NotModified String[] systemClasses) { }
        @StaticSideEffects @Modified void setTempDirectory(@Independent(hc = true) @NotModified File dir) { }
        @Modified @GetSet("_war") void setWar(String war) { }
        //override from java.lang.Object, org.eclipse.jetty.server.handler.ContextHandler
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class WebDescriptor extends Descriptor
    @Container
    @Independent(absent = true)
    class WebDescriptor$ {
        //public enum MetaDataComplete extends Enum<MetaDataComplete>
        @ImmutableContainer
        class MetaDataComplete {
            @Independent @NotModified static final WebDescriptor.MetaDataComplete False = null;
            @Independent @NotModified static final WebDescriptor.MetaDataComplete NotSet = null;
            @Independent @NotModified static final WebDescriptor.MetaDataComplete True = null;
        }
        WebDescriptor$(@Independent(absent = true) @NotModified Resource xml) { }
        @Modified void addClassName(String className) { }
        //override from org.eclipse.jetty.webapp.Descriptor
        @StaticSideEffects @Modified
        void ensureParser() { }

        @Independent(absent = true) @NotModified @GetSet("_classNames")
        ArrayList<String> getClassNames() { return null; }
        @NotModified @GetSet("_majorVersion") int getMajorVersion() { return 0; }
        @Independent @NotModified @GetSet("_metaDataComplete")
        WebDescriptor.MetaDataComplete getMetaDataComplete() { return null; }
        @NotModified @GetSet("_minorVersion") int getMinorVersion() { return 0; }
        @Independent(absent = true) @NotModified @GetSet("_ordering") List<String> getOrdering() { return null; }
        @NotModified @GetSet("_distributable") boolean isDistributable() { return false; }
        @NotModified @GetSet("_isOrdered") boolean isOrdered() { return false; }
        //override from org.eclipse.jetty.webapp.Descriptor
        @StaticSideEffects @Independent @NotModified
        XmlParser newParser() { return null; }

        //override from org.eclipse.jetty.webapp.Descriptor
        @StaticSideEffects @Modified
        void parse() { }
        @Modified void processOrdering() { }
        @StaticSideEffects @Modified void processVersion() { }
        @Modified @GetSet("_distributable") void setDistributable(boolean distributable) { }
        //override from org.eclipse.jetty.webapp.Descriptor
        @Modified @GetSet("_validating")
        void setValidating(boolean validating) { }
    }

    //public class WebInfConfiguration extends AbstractConfiguration
    @Independent(absent = true)
    class WebInfConfiguration$ {
        static final String CONTAINER_JAR_PATTERN = null;
        static final String RESOURCE_URLS = null;
        static final String TEMPDIR_CONFIGURED = null;
        static final String WEBINF_JAR_PATTERN = null;
        WebInfConfiguration$() { }
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified

        void cloneConfigure(
            @Independent @NotModified WebAppContext template,
            @Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void configure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @Modified
        void deconfigure(@Independent(absent = true) @Modified WebAppContext context) { }

        @UnmodifiableView @Independent @NotModified
        File findWorkDirectory(@Independent @Modified WebAppContext context) { return null; }

        @UnmodifiableView @StaticSideEffects @NotModified
        static String getCanonicalNameForWebAppTmpDir(@Independent @Modified WebAppContext context) { return null; }
        @NotModified boolean isTempWorkDirectory(@Independent @NotModified File tmpDir) { return false; }
        @StaticSideEffects @NotModified
        void makeTempDirectory(
            @Independent @NotModified File parent,
            @Independent @Modified WebAppContext context,
            boolean deleteExisting) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @Modified
        void preConfigure(@Independent(absent = true) @Modified WebAppContext context) { }
        @StaticSideEffects @NotModified void resolveTempDirectory(@Independent @Modified WebAppContext context) { }
        @StaticSideEffects @Modified void unpack(@Independent(absent = true) @Modified WebAppContext context) { }
    }

    //public class WebXmlConfiguration extends AbstractConfiguration
    @Immutable(hc = true)
    @Independent
    class WebXmlConfiguration$ {
        WebXmlConfiguration$() { }
        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void configure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void deconfigure(@Independent @Modified WebAppContext context) { }

        //override from org.eclipse.jetty.webapp.AbstractConfiguration, org.eclipse.jetty.webapp.Configuration
        @StaticSideEffects @NotModified
        void preConfigure(@Independent @Modified WebAppContext context) { }
    }
}
