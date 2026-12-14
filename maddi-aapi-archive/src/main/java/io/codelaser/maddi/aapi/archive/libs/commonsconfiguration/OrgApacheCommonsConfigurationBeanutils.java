package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.util.Map;
import java.util.Set;
import org.apache.commons.beanutils.DynaBean;
import org.apache.commons.beanutils.DynaClass;
import org.apache.commons.beanutils.DynaProperty;
import org.apache.commons.configuration.Configuration;
import org.apache.commons.configuration.HierarchicalConfiguration;
import org.apache.commons.configuration.SubnodeConfiguration;
import org.apache.commons.configuration.beanutils.BeanDeclaration;
import org.apache.commons.configuration.beanutils.BeanFactory;
import org.apache.commons.configuration.beanutils.DefaultBeanFactory;
import org.apache.commons.configuration.tree.ConfigurationNode;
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
public class OrgApacheCommonsConfigurationBeanutils {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.beanutils";
    //public interface BeanDeclaration
    @FinalFields
    @Container
    @Independent(hc = true)
    class BeanDeclaration$ {
        @Modified String getBeanClassName() { return null; }
        @UnmodifiableView @Modified String getBeanFactoryName() { return null; }
        @UnmodifiableView @Independent @Modified Object getBeanFactoryParameter() { return null; }
        @Independent @Modified Map getBeanProperties() { return null; }
        @Independent(hc = true) @Modified Map getNestedBeanDeclarations() { return null; }
    }

    //public interface BeanFactory
    @FinalFields
    @Independent
    class BeanFactory$ {
        @Independent @Modified
        Object createBean(
            Class arg0,
            @Independent @Modified BeanDeclaration arg1,
            @Independent @NotModified Object arg2) { return null; }
        @NotModified Class getDefaultBeanClass() { return null; }
    }

    //public class BeanHelper
    @Independent(absent = true)
    class BeanHelper$ {
        @UnmodifiableView @Independent @NotModified
        static Object createBean(@Independent @Modified BeanDeclaration data) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Object createBean(@Independent @Modified BeanDeclaration data, Class defaultClass) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Object createBean(
            @Independent @Modified BeanDeclaration data,
            Class defaultClass,
            @Independent @NotModified Object param) { return null; }

        @UnmodifiableView @Independent(absent = true) @Modified
        static BeanFactory deregisterBeanFactory(String name) { return null; }
        @Independent(absent = true) @NotModified static BeanFactory getDefaultBeanFactory() { return null; }
        @NotModified
        static void initBean(@Independent @Modified Object bean, @Independent @Modified BeanDeclaration data) { }

        @Modified
        static void registerBeanFactory(String name, @Independent(absent = true) @NotModified BeanFactory factory) { }
        @Independent(absent = true) @NotModified static Set registeredFactoryNames() { return null; }
        @Modified static void setDefaultBeanFactory(@Independent(absent = true) @Modified BeanFactory factory) { }
    }

    //public class ConfigurationDynaBean extends ConfigurationMap implements DynaBean
    @FinalFields
    @Independent(absent = true)
    class ConfigurationDynaBean$ {
        ConfigurationDynaBean$(@Independent(absent = true) @NotModified Configuration configuration) { }
        //override from org.apache.commons.beanutils.DynaBean
        @Modified
        boolean contains(String name, String key) { return false; }

        //override from org.apache.commons.beanutils.DynaBean
        @UnmodifiableView @Independent(absent = true) @Modified
        Object get(String name) { return null; }

        //override from org.apache.commons.beanutils.DynaBean
        @UnmodifiableView @Independent @Modified
        Object get(String name, String key) { return null; }

        //override from org.apache.commons.beanutils.DynaBean
        @UnmodifiableView @Independent @Modified
        Object get(String name, int index) { return null; }

        //override from org.apache.commons.beanutils.DynaBean
        @StaticSideEffects @Independent(absent = true) @Modified
        DynaClass getDynaClass() { return null; }

        //override from org.apache.commons.beanutils.DynaBean
        @Modified
        void remove(String name, String key) { }

        //override from org.apache.commons.beanutils.DynaBean
        @Modified
        void set(String name, @Independent @Modified Object value) { }

        //override from org.apache.commons.beanutils.DynaBean
        @Modified
        void set(String name, String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.beanutils.DynaBean
        @Modified
        void set(String name, int index, @Independent @Modified Object value) { }
    }

    //public class ConfigurationDynaClass implements DynaClass
    @FinalFields
    @Independent(absent = true)
    class ConfigurationDynaClass$ {
        ConfigurationDynaClass$(@Independent(absent = true) @Modified Configuration configuration) { }
        //override from org.apache.commons.beanutils.DynaClass
        @Independent @Modified
        DynaProperty[] getDynaProperties() { return null; }

        //override from org.apache.commons.beanutils.DynaClass
        @Independent @Modified
        DynaProperty getDynaProperty(String name) { return null; }

        //override from org.apache.commons.beanutils.DynaClass
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.apache.commons.beanutils.DynaClass
        @StaticSideEffects @Independent(absent = true) @NotModified
        DynaBean newInstance() { return null; }
    }

    //public class DefaultBeanFactory implements BeanFactory
    @Immutable(hc = true)
    @Independent
    class DefaultBeanFactory$ {
        @Independent @NotModified static final DefaultBeanFactory INSTANCE = null;
        DefaultBeanFactory$() { }
        //override from org.apache.commons.configuration.beanutils.BeanFactory
        @UnmodifiableView @Independent @Modified

        Object createBean(
            Class beanClass,
            @Independent @Modified BeanDeclaration data,
            @Independent @NotModified Object parameter) { return null; }

        //override from org.apache.commons.configuration.beanutils.BeanFactory
        @NotModified
        Class getDefaultBeanClass() { return null; }
    }

    //public class XMLBeanDeclaration implements BeanDeclaration
    @FinalFields
    @Independent(absent = true)
    class XMLBeanDeclaration$ {
        static final String ATTR_BEAN_CLASS = null;
        static final String ATTR_BEAN_FACTORY = null;
        static final String ATTR_FACTORY_PARAM = null;
        static final String ATTR_PREFIX = null;
        static final String RESERVED_PREFIX = null;
        XMLBeanDeclaration$(@Independent(absent = true) @Modified HierarchicalConfiguration config) { }
        XMLBeanDeclaration$(@Independent(absent = true) @Modified HierarchicalConfiguration config, String key) { }
        XMLBeanDeclaration$(
            @Independent(absent = true) @Modified HierarchicalConfiguration config,
            String key,
            boolean optional) { }

        XMLBeanDeclaration$(
            @Independent(absent = true) @Modified SubnodeConfiguration config,
            @Independent(absent = true) @NotModified ConfigurationNode node) { }

        //override from org.apache.commons.configuration.beanutils.BeanDeclaration
        @UnmodifiableView @Modified
        String getBeanClassName() { return null; }

        //override from org.apache.commons.configuration.beanutils.BeanDeclaration
        @UnmodifiableView @Modified
        String getBeanFactoryName() { return null; }

        //override from org.apache.commons.configuration.beanutils.BeanDeclaration
        @UnmodifiableView @Independent @Modified
        Object getBeanFactoryParameter() { return null; }

        //override from org.apache.commons.configuration.beanutils.BeanDeclaration
        @Independent @Modified
        Map getBeanProperties() { return null; }

        @Independent(absent = true) @NotModified @GetSet("configuration")
        SubnodeConfiguration getConfiguration() { return null; }

        //override from org.apache.commons.configuration.beanutils.BeanDeclaration
        @Independent(hc = true) @Modified
        Map getNestedBeanDeclarations() { return null; }
        @Independent(absent = true) @NotModified @GetSet("node") ConfigurationNode getNode() { return null; }
    }
}
