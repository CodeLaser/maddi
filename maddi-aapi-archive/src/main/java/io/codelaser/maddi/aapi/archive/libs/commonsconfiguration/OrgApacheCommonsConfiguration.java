package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.awt.Color;
import java.io.*;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.net.URL;
import java.util.*;
import javax.naming.Context;
import javax.sql.DataSource;
import javax.xml.parsers.DocumentBuilder;
import org.apache.commons.collections.ExtendedProperties;
import org.apache.commons.configuration.*;
import org.apache.commons.configuration.event.ConfigurationEvent;
import org.apache.commons.configuration.interpol.ConfigurationInterpolator;
import org.apache.commons.configuration.reloading.ReloadingStrategy;
import org.apache.commons.configuration.tree.ConfigurationNode;
import org.apache.commons.configuration.tree.ExpressionEngine;
import org.apache.commons.configuration.tree.NodeCombiner;
import org.apache.commons.lang.text.StrSubstitutor;
import org.apache.commons.logging.Log;
import org.w3c.dom.Document;
import org.xml.sax.*;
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
import io.codelaser.maddi.annotation.type.UtilityClass;
@Independent(absent = true)
public class OrgApacheCommonsConfiguration {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration";
    //public abstract class AbstractConfiguration extends EventSource implements Configuration
    @Independent(absent = true)
    class AbstractConfiguration$ {
        static final int EVENT_ADD_PROPERTY = 0;
        static final int EVENT_CLEAR = 0;
        static final int EVENT_CLEAR_PROPERTY = 0;
        static final int EVENT_READ_PROPERTY = 0;
        static final int EVENT_SET_PROPERTY = 0;
        AbstractConfiguration$() { }
        @Modified void addErrorLogListener() { }
        //override from org.apache.commons.configuration.Configuration
        @Modified
        void addProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String arg0) { return false; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        BigDecimal getBigDecimal(String key) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        BigDecimal getBigDecimal(String key, @Independent @NotModified BigDecimal defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        BigInteger getBigInteger(String key) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        BigInteger getBigInteger(String key, @Independent @NotModified BigInteger defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        boolean getBoolean(String key) { return false; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Boolean getBoolean(String key, @Independent @NotModified Boolean defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        boolean getBoolean(String key, boolean defaultValue) { return false; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        byte getByte(String key) { return 0; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Byte getByte(String key, @Independent @NotModified Byte defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        byte getByte(String key, byte defaultValue) { return 0; }
        @NotModified static char getDefaultListDelimiter() { return '\0'; }
        @NotModified static char getDelimiter() { return '\0'; }
        //override from org.apache.commons.configuration.Configuration
        @Modified
        double getDouble(String key) { return 0.0; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Double getDouble(String key, @Independent @NotModified Double defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        double getDouble(String key, double defaultValue) { return 0.0; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        float getFloat(String key) { return 0.0F; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Float getFloat(String key, @Independent @NotModified Float defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        float getFloat(String key, float defaultValue) { return 0.0F; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        int getInt(String key) { return 0; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        int getInt(String key, int defaultValue) { return 0; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Integer getInteger(String key, @Independent @NotModified Integer defaultValue) { return null; }
        @Independent(absent = true) @Modified ConfigurationInterpolator getInterpolator() { return null; }
        //override from org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Iterator getKeys(String prefix) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Independent @Modified
        List getList(String key) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Independent @Modified
        List getList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @NotModified @GetSet("listDelimiter") char getListDelimiter() { return '\0'; }
        @Independent(absent = true) @NotModified @GetSet("log") Log getLogger() { return null; }
        //override from org.apache.commons.configuration.Configuration
        @Modified
        long getLong(String key) { return 0L; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Long getLong(String key, @Independent @NotModified Long defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        long getLong(String key, long defaultValue) { return 0L; }

        //override from org.apache.commons.configuration.Configuration
        @Independent @Modified
        Properties getProperties(String key) { return null; }

        @Independent @Modified
        Properties getProperties(String key, @Independent @NotModified Properties defaults) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Object getProperty(String arg0) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        short getShort(String key) { return 0; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Short getShort(String key, @Independent @NotModified Short defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Modified
        short getShort(String key, short defaultValue) { return 0; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Modified
        String getString(String key) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @UnmodifiableView @Modified
        String getString(String key, String defaultValue) { return null; }

        //override from org.apache.commons.configuration.Configuration
        @Independent @Modified
        String[] getStringArray(String key) { return null; }
        @Independent(absent = true) @Modified StrSubstitutor getSubstitutor() { return null; }
        @NotModified @GetSet("delimiterParsingDisabled") boolean isDelimiterParsingDisabled() { return false; }
        //override from org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
        @NotModified @GetSet("throwExceptionOnMissing") boolean isThrowExceptionOnMissing() { return false; }
        @Modified static void setDefaultListDelimiter(char delimiter) { }
        @Modified static void setDelimiter(char delimiter) { }
        @Modified @GetSet("delimiterParsingDisabled")
        void setDelimiterParsingDisabled(boolean delimiterParsingDisabled) { }
        @Modified @GetSet("listDelimiter") void setListDelimiter(char listDelimiter) { }
        @Modified void setLogger(@Independent(absent = true) @Modified Log log) { }
        //override from org.apache.commons.configuration.Configuration
        @Modified
        void setProperty(String key, @Independent @Modified Object value) { }

        @Modified @GetSet("throwExceptionOnMissing")
        void setThrowExceptionOnMissing(boolean throwExceptionOnMissing) { }

        //override from org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Configuration subset(String prefix) { return null; }
    }

    //public abstract class AbstractFileConfiguration extends BaseConfiguration implements FileConfiguration
    @Independent(absent = true)
    class AbstractFileConfiguration$ {
        static final int EVENT_RELOAD = 0;
        AbstractFileConfiguration$() { }
        @StaticSideEffects AbstractFileConfiguration$(String fileName) { }
        @StaticSideEffects AbstractFileConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects AbstractFileConfiguration$(@Independent @NotModified URL url) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void addProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from java.lang.Object, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.Configuration
        @StaticSideEffects @Modified
        boolean containsKey(String key) { return false; }

        //override from org.apache.commons.configuration.FileConfiguration
        @NotModified @GetSet("basePath")
        String getBasePath() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @NotModified @GetSet("encoding")
        String getEncoding() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @Independent @NotModified
        File getFile() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @NotModified @GetSet("fileName")
        String getFileName() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.Configuration
        @StaticSideEffects @Independent(hc = true) @Modified
        Iterator getKeys() { return null; }
        @UnmodifiableView @NotModified String getPath() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @StaticSideEffects @Independent(hc = true) @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @Independent(absent = true) @NotModified @GetSet("strategy")
        ReloadingStrategy getReloadingStrategy() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @StaticSideEffects @Independent @NotModified
        URL getURL() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @NotModified @GetSet("autoSave")
        boolean isAutoSave() { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.Configuration
        @StaticSideEffects @Modified
        boolean isEmpty() { return false; }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load(String fileName) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent(absent = true) @Modified InputStream in) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @Modified InputStream in, String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent(absent = true) @Modified Reader arg0) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @NotModified URL url) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void reload() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(String fileName) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified OutputStream out) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified OutputStream out, String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent(absent = true) @Modified Writer arg0) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @NotModified URL url) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified @GetSet("autoSave")
        void setAutoSave(boolean autoSave) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setBasePath(String basePath) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified @GetSet("encoding")
        void setEncoding(String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setFile(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setFileName(String fileName) { }
        @Modified void setPath(String path) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void setProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setReloadingStrategy(@Independent(absent = true) @Modified ReloadingStrategy strategy) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setURL(@Independent @NotModified URL url) { }
    }

    //public abstract class AbstractHierarchicalFileConfiguration extends HierarchicalConfiguration implements FileConfiguration, ConfigurationListener
    @Independent(absent = true)
    class AbstractHierarchicalFileConfiguration$ {
        @StaticSideEffects AbstractHierarchicalFileConfiguration$(String fileName) { }
        @StaticSideEffects AbstractHierarchicalFileConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects AbstractHierarchicalFileConfiguration$(@Independent @NotModified URL url) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.HierarchicalConfiguration
        @Modified
        void clearTree(String key) { }

        //override from org.apache.commons.configuration.event.ConfigurationListener
        @Modified
        void configurationChanged(@Independent @NotModified ConfigurationEvent event) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @StaticSideEffects @Modified
        boolean containsKey(String key) { return false; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @NotModified
        String getBasePath() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @NotModified
        String getEncoding() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @Independent @NotModified
        File getFile() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @NotModified
        String getFileName() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @StaticSideEffects @Independent @Modified
        Iterator getKeys(String prefix) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @UnmodifiableView @StaticSideEffects @Independent @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @Independent(absent = true) @NotModified
        ReloadingStrategy getReloadingStrategy() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @UnmodifiableView @StaticSideEffects @Independent @NotModified
        URL getURL() { return null; }

        //override from org.apache.commons.configuration.FileConfiguration
        @NotModified
        boolean isAutoSave() { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @StaticSideEffects @Modified
        boolean isEmpty() { return false; }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load(String fileName) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent(absent = true) @Modified InputStream in) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @Modified InputStream in, String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent(absent = true) @Modified Reader arg0) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @NotModified URL url) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void reload() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save() { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(String fileName) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified OutputStream out) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified OutputStream out, String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent(absent = true) @Modified Writer arg0) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @NotModified URL url) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setAutoSave(boolean autoSave) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setBasePath(String basePath) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setEncoding(String encoding) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setFile(@Independent @NotModified File file) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setFileName(String fileName) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @Modified
        void setProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setReloadingStrategy(@Independent(absent = true) @Modified ReloadingStrategy strategy) { }

        //override from org.apache.commons.configuration.FileConfiguration
        @Modified
        void setURL(@Independent @NotModified URL url) { }
    }

    //public class BaseConfiguration extends AbstractConfiguration implements Cloneable
    @Container
    @Independent(absent = true)
    class BaseConfiguration$ {
        BaseConfiguration$() { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from java.lang.Object, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(hc = true) @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent(hc = true) @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
    }

    //public class BaseConfigurationXMLReader extends ConfigurationXMLReader
    @Independent(absent = true)
    class BaseConfigurationXMLReader$ {
        BaseConfigurationXMLReader$() { }
        BaseConfigurationXMLReader$(@Independent(absent = true) @Modified Configuration conf) { }
        @Independent(absent = true) @NotModified @GetSet("config") Configuration getConfiguration() { return null; }
        //override from org.apache.commons.configuration.ConfigurationXMLReader
        @Independent(absent = true) @NotModified
        Configuration getParsedConfiguration() { return null; }
        @Modified @GetSet("config") void setConfiguration(@Independent(absent = true) @Modified Configuration conf) { }
    }

    //public class CombinedConfiguration extends HierarchicalConfiguration implements ConfigurationListener, Cloneable
    @Independent(absent = true)
    class CombinedConfiguration$ {
        static final int EVENT_COMBINED_INVALIDATE = 0;
        CombinedConfiguration$() { }
        CombinedConfiguration$(@Independent(absent = true) @Modified NodeCombiner comb) { }
        @Modified void addConfiguration(@Independent(absent = true) @Modified AbstractConfiguration config) { }
        @Modified
        void addConfiguration(@Independent(absent = true) @Modified AbstractConfiguration config, String name) { }

        @Modified
        void addConfiguration(
            @Independent(absent = true) @Modified AbstractConfiguration config,
            String name,
            String at) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from java.lang.Object, org.apache.commons.configuration.HierarchicalConfiguration, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.event.ConfigurationListener
        @Modified
        void configurationChanged(@Independent @NotModified ConfigurationEvent event) { }

        @UnmodifiableView @Independent(absent = true) @NotModified
        Configuration getConfiguration(String name) { return null; }
        @Independent(absent = true) @NotModified Configuration getConfiguration(int index) { return null; }
        @Independent(absent = true) @NotModified Set getConfigurationNames() { return null; }
        @Independent(absent = true) @NotModified @GetSet("nodeCombiner")
        NodeCombiner getNodeCombiner() { return null; }
        @NotModified int getNumberOfConfigurations() { return 0; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration, org.apache.commons.configuration.HierarchicalConfiguration
        @UnmodifiableView @Independent @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.HierarchicalConfiguration
        @Independent(absent = true) @Modified
        ConfigurationNode getRootNode() { return null; }
        @Modified void invalidate() { }
        @NotModified @GetSet("forceReloadCheck") boolean isForceReloadCheck() { return false; }
        @Independent(absent = true) @Modified Configuration removeConfiguration(String name) { return null; }
        @Modified boolean removeConfiguration(@Independent @Modified Configuration config) { return false; }
        @Independent(absent = true) @Modified Configuration removeConfigurationAt(int index) { return null; }
        @Modified @GetSet("forceReloadCheck") void setForceReloadCheck(boolean forceReloadCheck) { }
        @Modified void setNodeCombiner(@Independent(absent = true) @Modified NodeCombiner nodeCombiner) { }
    }

    //public class CompositeConfiguration extends AbstractConfiguration implements Cloneable
    @Independent(absent = true)
    class CompositeConfiguration$ {
        CompositeConfiguration$() { }
        CompositeConfiguration$(@Independent(absent = true) @Modified Collection configurations) { }
        CompositeConfiguration$(@Independent(absent = true) @Modified Configuration inMemoryConfiguration) { }
        CompositeConfiguration$(
            @Independent(absent = true) @Modified Configuration inMemoryConfiguration,
            @Independent(absent = true) @Modified Collection configurations) { }
        @Modified void addConfiguration(@Independent(absent = true) @Modified Configuration config) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from java.lang.Object, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }

        @UnmodifiableView @Independent(absent = true) @NotModified
        Configuration getConfiguration(int index) { return null; }

        @Independent(absent = true) @NotModified @GetSet("inMemoryConfiguration")
        Configuration getInMemoryConfiguration() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(hc = true) @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(hc = true) @Modified
        Iterator getKeys(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        List getList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @NotModified int getNumberOfConfigurations() { return 0; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent(hc = true) @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        String[] getStringArray(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
        @Modified void removeConfiguration(@Independent @NotModified Configuration config) { }
        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified @GetSet("delimiterParsingDisabled")
        void setDelimiterParsingDisabled(boolean delimiterParsingDisabled) { }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified @GetSet("listDelimiter")
        void setListDelimiter(char listDelimiter) { }
    }

    //public interface Configuration
    @FinalFields
    @Independent(absent = true)
    class Configuration$ {
        @Modified void addProperty(String arg0, @Independent @Modified Object arg1) { }
        @Modified void clear() { }
        @Modified void clearProperty(String arg0) { }
        @Modified boolean containsKey(String arg0) { return false; }
        @UnmodifiableView @Independent @Modified BigDecimal getBigDecimal(String arg0) { return null; }
        @UnmodifiableView @Independent @Modified
        BigDecimal getBigDecimal(String arg0, @Independent @NotModified BigDecimal arg1) { return null; }
        @UnmodifiableView @Independent @Modified BigInteger getBigInteger(String arg0) { return null; }
        @UnmodifiableView @Independent @Modified
        BigInteger getBigInteger(String arg0, @Independent @NotModified BigInteger arg1) { return null; }
        @Modified boolean getBoolean(String arg0) { return false; }
        @UnmodifiableView @Independent @Modified
        Boolean getBoolean(String arg0, @Independent @NotModified Boolean arg1) { return null; }
        @Modified boolean getBoolean(String arg0, boolean arg1) { return false; }
        @Modified byte getByte(String arg0) { return 0; }
        @UnmodifiableView @Independent @Modified
        Byte getByte(String arg0, @Independent @NotModified Byte arg1) { return null; }
        @Modified byte getByte(String arg0, byte arg1) { return 0; }
        @Modified double getDouble(String arg0) { return 0.0; }
        @UnmodifiableView @Independent @Modified
        Double getDouble(String arg0, @Independent @NotModified Double arg1) { return null; }
        @Modified double getDouble(String arg0, double arg1) { return 0.0; }
        @Modified float getFloat(String arg0) { return 0.0F; }
        @UnmodifiableView @Independent @Modified
        Float getFloat(String arg0, @Independent @NotModified Float arg1) { return null; }
        @Modified float getFloat(String arg0, float arg1) { return 0.0F; }
        @Modified int getInt(String arg0) { return 0; }
        @Modified int getInt(String arg0, int arg1) { return 0; }
        @UnmodifiableView @Independent @Modified
        Integer getInteger(String arg0, @Independent @NotModified Integer arg1) { return null; }
        @Independent(absent = true) @Modified Iterator getKeys() { return null; }
        @Independent(absent = true) @Modified Iterator getKeys(String arg0) { return null; }
        @Independent @Modified List getList(String arg0) { return null; }
        @Independent @Modified List getList(String arg0, @Independent(dependentReturnValue = true) @NotModified List arg1) { return null; }
        @Modified long getLong(String arg0) { return 0L; }
        @UnmodifiableView @Independent @Modified
        Long getLong(String arg0, @Independent @NotModified Long arg1) { return null; }
        @Modified long getLong(String arg0, long arg1) { return 0L; }
        @Independent @Modified Properties getProperties(String arg0) { return null; }
        @Independent(hc = true) @Modified Object getProperty(String arg0) { return null; }
        @Modified short getShort(String arg0) { return 0; }
        @UnmodifiableView @Independent @Modified
        Short getShort(String arg0, @Independent @NotModified Short arg1) { return null; }
        @Modified short getShort(String arg0, short arg1) { return 0; }
        @UnmodifiableView @Modified String getString(String arg0) { return null; }
        @UnmodifiableView @Modified String getString(String arg0, String arg1) { return null; }
        @Independent @Modified String[] getStringArray(String arg0) { return null; }
        @Modified boolean isEmpty() { return false; }
        @Modified void setProperty(String arg0, @Independent @Modified Object arg1) { }
        @Independent(absent = true) @Modified Configuration subset(String arg0) { return null; }
    }

    //public interface ConfigurationBuilder
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConfigurationBuilder$ {
        @Independent(absent = true) @Modified Configuration getConfiguration() { return null; }
    }

    //public interface ConfigurationComparator
    @Immutable(hc = true)
    @Independent
    class ConfigurationComparator$ {
        @NotModified
        boolean compare(@Independent @Modified Configuration arg0, @Independent @Modified Configuration arg1) {
            return false;
        }
    }

    //public final class ConfigurationConverter
    @UtilityClass
    class ConfigurationConverter$ {
        @Independent @NotModified
        static Configuration getConfiguration(@Independent(dependentReturnValue = true) @Modified Properties props) { return null; }

        @Independent @NotModified
        static Configuration getConfiguration(@Independent(dependentReturnValue = true) @Modified ExtendedProperties eprops) { return null; }

        @Independent @NotModified
        static ExtendedProperties getExtendedProperties(@Independent @Modified Configuration config) { return null; }
        @Independent @NotModified static Map getMap(@Independent(dependentReturnValue = true) @Modified Configuration config) { return null; }
        @Independent @NotModified
        static Properties getProperties(@Independent @Modified Configuration config) { return null; }
    }

    //public class ConfigurationException extends NestableException
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConfigurationException$ {
        ConfigurationException$() { }
        ConfigurationException$(String message) { }
        ConfigurationException$(String message, @Independent @NotModified Throwable cause) { }
        ConfigurationException$(@Independent @NotModified Throwable cause) { }
    }

    //public class ConfigurationFactory
    @Independent
    class ConfigurationFactory$ {
        //public static class AdditionalConfigurationData
        @Independent(absent = true)
        class AdditionalConfigurationData {
            AdditionalConfigurationData() { }
            @Modified @GetSet("configuration")
            void addConfiguration(@Independent(absent = true) @Modified Configuration config) { }
            @NotModified @GetSet("at") String getAt() { return null; }
            @Independent(absent = true) @NotModified @GetSet("configuration")
            Configuration getConfiguration() { return null; }
            @Modified @GetSet("at") void setAt(String string) { }
        }

        //public static class ConfigurationBuilder
        @FinalFields
        @Independent(absent = true)
        class ConfigurationBuilder {
            ConfigurationBuilder() { }
            @Modified
            void addAdditionalConfig(
                @Independent(absent = true) @NotModified ConfigurationFactory.AdditionalConfigurationData data) { }
            @Modified void addConfiguration(@Independent(absent = true) @Modified Configuration conf) { }
            @Independent(absent = true) @Modified CompositeConfiguration getConfiguration() { return null; }
        }

        //public class DigesterConfigurationFactory extends AbstractObjectCreationFactory
        @FinalFields
        @Independent(absent = true)
        class DigesterConfigurationFactory {
            DigesterConfigurationFactory(Class clazz) { }
            //override from org.apache.commons.digester.AbstractObjectCreationFactory, org.apache.commons.digester.ObjectCreationFactory
            @UnmodifiableView @Independent @NotModified
            Object createObject(@Independent @Modified Attributes attribs) { return null; }
        }

        //public class FileConfigurationFactory extends DigesterConfigurationFactory
        @FinalFields
        @Independent(absent = true)
        class FileConfigurationFactory {
            FileConfigurationFactory(Class clazz) { }
            //override from org.apache.commons.configuration.ConfigurationFactory.DigesterConfigurationFactory, org.apache.commons.digester.AbstractObjectCreationFactory, org.apache.commons.digester.ObjectCreationFactory
            @Independent @NotModified
            Object createObject(@Independent @Modified Attributes attributes) { return null; }
        }

        //public class PropertiesConfigurationFactory extends FileConfigurationFactory
        @FinalFields
        @Independent(absent = true)
        class PropertiesConfigurationFactory { PropertiesConfigurationFactory() { } }

        //public class PropertyListConfigurationFactory extends FileConfigurationFactory
        @FinalFields
        @Independent(absent = true)
        class PropertyListConfigurationFactory { PropertyListConfigurationFactory() { } }
        ConfigurationFactory$() { }
        ConfigurationFactory$(String configurationFileName) { }
        @UnmodifiableView @NotModified String getBasePath() { return null; }
        @StaticSideEffects @Independent @NotModified Configuration getConfiguration() { return null; }
        @NotModified @GetSet("configurationFileName") String getConfigurationFileName() { return null; }
        @Independent @NotModified @GetSet("configurationURL") URL getConfigurationURL() { return null; }
        @NotModified @GetSet("digesterRuleNamespaceURI") String getDigesterRuleNamespaceURI() { return null; }
        @Independent @NotModified @GetSet("digesterRules") URL getDigesterRules() { return null; }
        @Modified @GetSet("basePath") void setBasePath(String basePath) { }
        @Modified void setConfigurationFileName(String configurationFileName) { }
        @Modified void setConfigurationURL(@Independent @NotModified URL url) { }
        @Modified @GetSet("digesterRuleNamespaceURI")
        void setDigesterRuleNamespaceURI(String digesterRuleNamespaceURI) { }

        @Modified @GetSet("digesterRules")
        void setDigesterRules(@Independent(absent = true) @NotModified URL digesterRules) { }
    }

    //public class ConfigurationKey implements Serializable
    @FinalFields
    @Container
    @Independent
    class ConfigurationKey$ {
        static final String ESCAPED_DELIMITER = null;
        static final char PROPERTY_DELIMITER = '\0';
        //public class KeyIterator implements Iterator, Cloneable
        @Container
        @Independent
        class KeyIterator {
            KeyIterator() { }
            //override from java.lang.Object
            @UnmodifiableView @Independent @NotModified
            protected Object clone() { return null; }
            @UnmodifiableView @NotModified String currentKey() { return null; }
            @UnmodifiableView @NotModified String currentKey(boolean decorated) { return null; }
            @NotModified @GetSet("indexValue") int getIndex() { return 0; }
            @NotModified @GetSet("hasIndex") boolean hasIndex() { return false; }
            //override from java.util.Iterator
            @NotModified
            boolean hasNext() { return false; }
            @NotModified @GetSet("attribute") boolean isAttribute() { return false; }
            //override from java.util.Iterator
            @UnmodifiableView @Independent @Modified
            Object next() { return null; }
            @UnmodifiableView @Modified String nextKey() { return null; }
            @UnmodifiableView @Modified String nextKey(boolean decorated) { return null; }
            //override from java.util.Iterator
            @NotModified
            void remove() { }
        }
        ConfigurationKey$() { }
        ConfigurationKey$(String key) { }
        @Fluent @Independent @Modified ConfigurationKey append(String property) { return null; }
        @Fluent @Independent @Modified ConfigurationKey appendAttribute(String attr) { return null; }
        @Fluent @Independent @Modified ConfigurationKey appendIndex(int index) { return null; }
        @UnmodifiableView @NotModified static String attributeName(String key) { return null; }
        @Independent @NotModified
        ConfigurationKey commonKey(@Independent @NotModified ConfigurationKey other) { return null; }
        @UnmodifiableView @NotModified static String constructAttributeKey(String key) { return null; }
        @Independent @NotModified
        ConfigurationKey differenceKey(@Independent @NotModified ConfigurationKey other) { return null; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object c) { return false; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAttributeKey() { return false; }
        @NotModified static boolean isAttributeKey(String key) { return false; }
        @Independent @NotModified ConfigurationKey.KeyIterator iterator() { return null; }
        @NotModified int length() { return 0; }
        @Modified void setLength(int len) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class ConfigurationMap extends AbstractMap
    @FinalFields
    @Independent(absent = true)
    class ConfigurationMap$ {
        ConfigurationMap$(@Independent(absent = true) @Modified Configuration configuration) { }
        //override from java.util.AbstractMap, java.util.Map
        @Independent(absent = true) @Modified
        Set entrySet() { return null; }

        //override from java.util.AbstractMap, java.util.Map
        @UnmodifiableView @Independent @Modified
        Object get(@Independent @NotModified Object key) { return null; }

        @Independent(absent = true) @NotModified @GetSet("configuration")
        Configuration getConfiguration() { return null; }

        //override from java.util.AbstractMap, java.util.Map
        @UnmodifiableView @Independent @Modified
        Object put(@Independent @NotModified Object key, @Independent @Modified Object value) { return null; }
    }

    //public class ConfigurationRuntimeException extends NestableRuntimeException
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConfigurationRuntimeException$ {
        ConfigurationRuntimeException$() { }
        ConfigurationRuntimeException$(String message) { }
        ConfigurationRuntimeException$(String message, @Independent @NotModified Throwable cause) { }
        ConfigurationRuntimeException$(@Independent @NotModified Throwable cause) { }
    }

    //public final class ConfigurationUtils
    @FinalFields
    @Independent
    class ConfigurationUtils$ {
        @NotModified
        static void append(@Independent @Modified Configuration source, @Independent @Modified Configuration target) { }

        @UnmodifiableView @Independent @NotModified
        static Configuration cloneConfiguration(@Independent @NotModified Configuration config) { return null; }

        @Independent @NotModified
        static HierarchicalConfiguration convertToHierarchical(@Independent(dependentReturnValue = true) @Modified Configuration conf) { return null; }

        @NotModified
        static void copy(@Independent @Modified Configuration source, @Independent @Modified Configuration target) { }

        @NotModified
        static void dump(@Independent @Modified Configuration configuration, @Independent @Modified PrintStream out) { }

        @NotModified
        static void dump(@Independent @Modified Configuration configuration, @Independent @Modified PrintWriter out) { }
        @NotModified static void enableRuntimeExceptions(@Independent @Modified Configuration src) { }
        @UnmodifiableView @Independent @NotModified
        static File fileFromURL(@Independent @NotModified URL url) { return null; }

        @UnmodifiableView @Independent @NotModified
        static File getFile(String basePath, String fileName) { return null; }
        @UnmodifiableView @Independent @NotModified static URL getURL(String basePath, String file) { return null; }
        @UnmodifiableView @Independent @Modified static URL locate(String name) { return null; }
        @UnmodifiableView @Independent @Modified static URL locate(String base, String name) { return null; }
        @UnmodifiableView @NotModified
        static String toString(@Independent @Modified Configuration configuration) { return null; }
    }

    //public abstract class ConfigurationXMLReader implements XMLReader
    @Independent(absent = true)
    class ConfigurationXMLReader$ {
        //override from org.xml.sax.XMLReader
        @Independent(absent = true) @NotModified @GetSet("contentHandler")
        ContentHandler getContentHandler() { return null; }

        //override from org.xml.sax.XMLReader
        @Independent @NotModified
        DTDHandler getDTDHandler() { return null; }

        //override from org.xml.sax.XMLReader
        @Independent @NotModified
        EntityResolver getEntityResolver() { return null; }

        //override from org.xml.sax.XMLReader
        @Independent @NotModified
        ErrorHandler getErrorHandler() { return null; }
        @Independent(absent = true) @NotModified @GetSet("exception") SAXException getException() { return null; }
        //override from org.xml.sax.XMLReader
        @NotModified
        boolean getFeature(String name) { return false; }
        @Independent(absent = true) @NotModified Configuration getParsedConfiguration() { return null; }
        //override from org.xml.sax.XMLReader
        @Independent @NotModified
        Object getProperty(String name) { return null; }
        @NotModified @GetSet("rootName") String getRootName() { return null; }
        //override from org.xml.sax.XMLReader
        @Modified
        void parse(String systemId) { }

        //override from org.xml.sax.XMLReader
        @Modified
        void parse(@Independent @NotModified InputSource input) { }

        //override from org.xml.sax.XMLReader
        @Modified @GetSet("contentHandler")
        void setContentHandler(@Independent(absent = true) @Modified ContentHandler handler) { }

        //override from org.xml.sax.XMLReader
        @NotModified
        void setDTDHandler(@Independent @NotModified DTDHandler handler) { }

        //override from org.xml.sax.XMLReader
        @NotModified
        void setEntityResolver(@Independent @NotModified EntityResolver resolver) { }

        //override from org.xml.sax.XMLReader
        @NotModified
        void setErrorHandler(@Independent @NotModified ErrorHandler handler) { }

        //override from org.xml.sax.XMLReader
        @NotModified
        void setFeature(String name, boolean value) { }

        //override from org.xml.sax.XMLReader
        @NotModified
        void setProperty(String name, @Independent @NotModified Object value) { }
        @Modified @GetSet("rootName") void setRootName(String string) { }
    }

    //public class ConversionException extends ConfigurationRuntimeException
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConversionException$ {
        ConversionException$() { }
        ConversionException$(String message) { }
        ConversionException$(String message, @Independent @NotModified Throwable cause) { }
        ConversionException$(@Independent @NotModified Throwable cause) { }
    }

    //public class DataConfiguration extends AbstractConfiguration implements Serializable
    @Independent(absent = true)
    class DataConfiguration$ {
        static final String DATE_FORMAT_KEY = null;
        static final String DEFAULT_DATE_FORMAT = null;
        DataConfiguration$(@Independent(absent = true) @Modified Configuration configuration) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }
        @Independent @Modified BigDecimal[] getBigDecimalArray(String key) { return null; }
        @Independent @Modified
        BigDecimal[] getBigDecimalArray(String key, @Independent(dependentReturnValue = true) @NotModified BigDecimal[] defaultValue) { return null; }
        @Independent @Modified List getBigDecimalList(String key) { return null; }
        @Independent @Modified
        List getBigDecimalList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified BigInteger[] getBigIntegerArray(String key) { return null; }
        @Independent @Modified
        BigInteger[] getBigIntegerArray(String key, @Independent(dependentReturnValue = true) @NotModified BigInteger[] defaultValue) { return null; }
        @Independent @Modified List getBigIntegerList(String key) { return null; }
        @Independent @Modified
        List getBigIntegerList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified boolean[] getBooleanArray(String key) { return null; }
        @Independent @Modified
        boolean[] getBooleanArray(String key, @Independent(dependentReturnValue = true) @NotModified boolean[] defaultValue) { return null; }
        @Independent @Modified List getBooleanList(String key) { return null; }
        @Independent @Modified
        List getBooleanList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified byte[] getByteArray(String key) { return null; }
        @Independent @Modified
        byte[] getByteArray(String key, @Independent(dependentReturnValue = true) @NotModified byte[] defaultValue) { return null; }
        @Independent @Modified List getByteList(String key) { return null; }
        @Independent @Modified
        List getByteList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified Calendar getCalendar(String key) { return null; }
        @Independent @Modified Calendar getCalendar(String key, String format) { return null; }
        @Independent @Modified
        Calendar getCalendar(String key, @Independent(dependentReturnValue = true) @NotModified Calendar defaultValue) { return null; }

        @Independent @Modified
        Calendar getCalendar(String key, @Independent(dependentReturnValue = true) @NotModified Calendar defaultValue, String format) { return null; }
        @Independent @Modified Calendar[] getCalendarArray(String key) { return null; }
        @Independent @Modified Calendar[] getCalendarArray(String key, String format) { return null; }
        @Independent @Modified
        Calendar[] getCalendarArray(String key, @Independent(dependentReturnValue = true) @NotModified Calendar[] defaultValue) { return null; }

        @Independent @Modified
        Calendar[] getCalendarArray(String key, @Independent(dependentReturnValue = true) @NotModified Calendar[] defaultValue, String format) {
            return null;
        }
        @Independent @Modified List getCalendarList(String key) { return null; }
        @Independent @Modified List getCalendarList(String key, String format) { return null; }
        @Independent @Modified
        List getCalendarList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        @Independent @Modified
        List getCalendarList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue, String format) { return null; }
        @UnmodifiableView @Independent @Modified Color getColor(String key) { return null; }
        @UnmodifiableView @Independent @Modified
        Color getColor(String key, @Independent @NotModified Color defaultValue) { return null; }
        @Independent @Modified Color[] getColorArray(String key) { return null; }
        @Independent @Modified
        Color[] getColorArray(String key, @Independent(dependentReturnValue = true) @NotModified Color[] defaultValue) { return null; }
        @Independent @Modified List getColorList(String key) { return null; }
        @Independent @Modified
        List getColorList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        @Independent(absent = true) @NotModified @GetSet("configuration")
        Configuration getConfiguration() { return null; }
        @Independent @Modified Date getDate(String key) { return null; }
        @Independent @Modified Date getDate(String key, String format) { return null; }
        @Independent @Modified Date getDate(String key, @Independent(dependentReturnValue = true) @NotModified Date defaultValue) { return null; }
        @Independent @Modified
        Date getDate(String key, @Independent(dependentReturnValue = true) @NotModified Date defaultValue, String format) { return null; }
        @Independent @Modified Date[] getDateArray(String key) { return null; }
        @Independent @Modified Date[] getDateArray(String key, String format) { return null; }
        @Independent @Modified
        Date[] getDateArray(String key, @Independent(dependentReturnValue = true) @NotModified Date[] defaultValue) { return null; }

        @Independent @Modified
        Date[] getDateArray(String key, @Independent(dependentReturnValue = true) @NotModified Date[] defaultValue, String format) { return null; }
        @Independent @Modified List getDateList(String key) { return null; }
        @Independent @Modified List getDateList(String key, String format) { return null; }
        @Independent @Modified
        List getDateList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        @Independent @Modified
        List getDateList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue, String format) { return null; }
        @Independent @Modified double[] getDoubleArray(String key) { return null; }
        @Independent @Modified
        double[] getDoubleArray(String key, @Independent(dependentReturnValue = true) @NotModified double[] defaultValue) { return null; }
        @Independent @Modified List getDoubleList(String key) { return null; }
        @Independent @Modified
        List getDoubleList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified float[] getFloatArray(String key) { return null; }
        @Independent @Modified
        float[] getFloatArray(String key, @Independent(dependentReturnValue = true) @NotModified float[] defaultValue) { return null; }
        @Independent @Modified List getFloatList(String key) { return null; }
        @Independent @Modified
        List getFloatList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified int[] getIntArray(String key) { return null; }
        @Independent @Modified
        int[] getIntArray(String key, @Independent(dependentReturnValue = true) @NotModified int[] defaultValue) { return null; }
        @Independent @Modified List getIntegerList(String key) { return null; }
        @Independent @Modified
        List getIntegerList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Iterator getKeys() { return null; }
        @UnmodifiableView @Independent @Modified Locale getLocale(String key) { return null; }
        @UnmodifiableView @Independent @Modified
        Locale getLocale(String key, @Independent @NotModified Locale defaultValue) { return null; }
        @Independent @Modified Locale[] getLocaleArray(String key) { return null; }
        @Independent @Modified
        Locale[] getLocaleArray(String key, @Independent(dependentReturnValue = true) @NotModified Locale[] defaultValue) { return null; }
        @Independent @Modified List getLocaleList(String key) { return null; }
        @Independent @Modified
        List getLocaleList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @Independent @Modified long[] getLongArray(String key) { return null; }
        @Independent @Modified
        long[] getLongArray(String key, @Independent(dependentReturnValue = true) @NotModified long[] defaultValue) { return null; }
        @Independent @Modified List getLongList(String key) { return null; }
        @Independent @Modified
        List getLongList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Object getProperty(String key) { return null; }
        @Independent @Modified short[] getShortArray(String key) { return null; }
        @Independent @Modified
        short[] getShortArray(String key, @Independent(dependentReturnValue = true) @NotModified short[] defaultValue) { return null; }
        @Independent @Modified List getShortList(String key) { return null; }
        @Independent @Modified
        List getShortList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }
        @UnmodifiableView @Independent @Modified URL getURL(String key) { return null; }
        @UnmodifiableView @Independent @Modified
        URL getURL(String key, @Independent @NotModified URL defaultValue) { return null; }
        @Independent @Modified URL[] getURLArray(String key) { return null; }
        @Independent @Modified
        URL[] getURLArray(String key, @Independent(dependentReturnValue = true) @NotModified URL[] defaultValue) { return null; }
        @Independent @Modified List getURLList(String key) { return null; }
        @Independent @Modified
        List getURLList(String key, @Independent(dependentReturnValue = true) @NotModified List defaultValue) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
    }

    //public class DatabaseConfiguration extends AbstractConfiguration
    @Independent(absent = true)
    class DatabaseConfiguration$ {
        DatabaseConfiguration$(
            @Independent(absent = true) @Modified DataSource datasource,
            String table,
            String keyColumn,
            String valueColumn) { }

        DatabaseConfiguration$(
            @Independent(absent = true) @Modified DataSource datasource,
            String table,
            String nameColumn,
            String keyColumn,
            String valueColumn,
            String name) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void addProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }
        @Independent(absent = true) @NotModified @GetSet("datasource") DataSource getDatasource() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
    }

    //public class DefaultConfigurationBuilder extends XMLConfiguration implements ConfigurationBuilder
    @Independent(absent = true)
    class DefaultConfigurationBuilder$ {
        static final String ADDITIONAL_NAME = null;
        //public static class ConfigurationDeclaration extends XMLBeanDeclaration
        @FinalFields
        @Independent(absent = true)
        class ConfigurationDeclaration {
            ConfigurationDeclaration(
                @Independent(absent = true) @Modified DefaultConfigurationBuilder builder,
                @Independent(absent = true) @Modified HierarchicalConfiguration config) { }
            @UnmodifiableView @Modified String getAt() { return null; }
            //override from org.apache.commons.configuration.beanutils.BeanDeclaration, org.apache.commons.configuration.beanutils.XMLBeanDeclaration
            @NotModified
            String getBeanClassName() { return null; }

            //override from org.apache.commons.configuration.beanutils.BeanDeclaration, org.apache.commons.configuration.beanutils.XMLBeanDeclaration
            @UnmodifiableView @NotModified
            String getBeanFactoryName() { return null; }

            @Independent(absent = true) @NotModified @GetSet("configurationBuilder")
            DefaultConfigurationBuilder getConfigurationBuilder() { return null; }
            @Modified boolean isForceCreate() { return false; }
            @Modified boolean isOptional() { return false; }
        }

        //public static class ConfigurationProvider extends DefaultBeanFactory
        @Independent
        class ConfigurationProvider {
            ConfigurationProvider() { }
            ConfigurationProvider(Class configClass) { }
            ConfigurationProvider(String configClassName) { }
            @UnmodifiableView @Independent @Modified
            AbstractConfiguration getConfiguration(
                @Independent @Modified DefaultConfigurationBuilder.ConfigurationDeclaration decl) { return null; }
            @NotModified @GetSet("configurationClass") Class getConfigurationClass() { return null; }
            @NotModified @GetSet("configurationClassName") String getConfigurationClassName() { return null; }
            @Independent @Modified
            AbstractConfiguration getEmptyConfiguration(
                @Independent @Modified DefaultConfigurationBuilder.ConfigurationDeclaration decl) { return null; }
            @Modified @GetSet("configurationClass") void setConfigurationClass(Class configurationClass) { }
            @Modified @GetSet("configurationClassName")
            void setConfigurationClassName(String configurationClassName) { }
        }

        //public static class FileConfigurationProvider extends ConfigurationProvider
        @Independent
        class FileConfigurationProvider {
            FileConfigurationProvider() { }
            FileConfigurationProvider(Class configClass) { }
            FileConfigurationProvider(String configClassName) { }
            //override from org.apache.commons.configuration.DefaultConfigurationBuilder.ConfigurationProvider
            @Independent @Modified

            AbstractConfiguration getConfiguration(
                @Independent @Modified DefaultConfigurationBuilder.ConfigurationDeclaration decl) { return null; }

            //override from org.apache.commons.configuration.DefaultConfigurationBuilder.ConfigurationProvider
            @Independent @Modified

            AbstractConfiguration getEmptyConfiguration(
                @Independent @Modified DefaultConfigurationBuilder.ConfigurationDeclaration decl) { return null; }
        }
        DefaultConfigurationBuilder$() { }
        DefaultConfigurationBuilder$(String fileName) { }
        DefaultConfigurationBuilder$(@Independent @NotModified File file) { }
        DefaultConfigurationBuilder$(@Independent @NotModified URL url) { }
        @Modified
        void addConfigurationProvider(
            String tagName,
            @Independent(absent = true) @NotModified DefaultConfigurationBuilder.ConfigurationProvider provider) { }

        //override from org.apache.commons.configuration.ConfigurationBuilder
        @StaticSideEffects @Independent(absent = true) @Modified
        Configuration getConfiguration() { return null; }

        @StaticSideEffects @Independent(absent = true) @Modified
        CombinedConfiguration getConfiguration(boolean load) { return null; }
        @UnmodifiableView @NotModified String getConfigurationBasePath() { return null; }
        @UnmodifiableView @Independent(absent = true) @NotModified
        DefaultConfigurationBuilder.ConfigurationProvider providerForTag(String tagName) { return null; }

        @UnmodifiableView @Independent(absent = true) @Modified
        DefaultConfigurationBuilder.ConfigurationProvider removeConfigurationProvider(String tagName) { return null; }
        @Modified @GetSet("configurationBasePath") void setConfigurationBasePath(String configurationBasePath) { }
    }

    //public interface FileConfiguration implements Configuration
    @FinalFields
    @Independent(absent = true)
    class FileConfiguration$ {
        @NotModified String getBasePath() { return null; }
        @NotModified String getEncoding() { return null; }
        @UnmodifiableView @Independent @NotModified File getFile() { return null; }
        @NotModified String getFileName() { return null; }
        @Independent(absent = true) @NotModified ReloadingStrategy getReloadingStrategy() { return null; }
        @UnmodifiableView @Independent @NotModified URL getURL() { return null; }
        @NotModified boolean isAutoSave() { return false; }
        @Modified void load() { }
        @Modified void load(String arg0) { }
        @Modified void load(@Independent @NotModified File arg0) { }
        @Modified void load(@Independent(absent = true) @Modified InputStream arg0) { }
        @Modified void load(@Independent @Modified InputStream arg0, String arg1) { }
        @Modified void load(@Independent @Modified Reader arg0) { }
        @Modified void load(@Independent @NotModified URL arg0) { }
        @Modified void reload() { }
        @Modified void save() { }
        @Modified void save(String arg0) { }
        @Modified void save(@Independent @NotModified File arg0) { }
        @Modified void save(@Independent @Modified OutputStream arg0) { }
        @Modified void save(@Independent @Modified OutputStream arg0, String arg1) { }
        @Modified void save(@Independent @Modified Writer arg0) { }
        @Modified void save(@Independent @NotModified URL arg0) { }
        @Modified void setAutoSave(boolean arg0) { }
        @Modified void setBasePath(String arg0) { }
        @Modified void setEncoding(String arg0) { }
        @Modified void setFile(@Independent @NotModified File arg0) { }
        @Modified void setFileName(String arg0) { }
        @Modified void setReloadingStrategy(@Independent(absent = true) @Modified ReloadingStrategy arg0) { }
        @Modified void setURL(@Independent @NotModified URL arg0) { }
    }

    //public class HierarchicalConfiguration extends AbstractConfiguration implements Serializable, Cloneable
    @Independent(absent = true)
    class HierarchicalConfiguration$ {
        static final int EVENT_ADD_NODES = 0;
        static final int EVENT_CLEAR_TREE = 0;
        //public static class Node extends DefaultConfigurationNode implements Serializable
        @Independent(absent = true)
        class Node {
            Node() { }
            Node(String name) { }
            Node(String name, @Independent(hc = true) @Modified Object value) { }
            Node(@Independent @NotModified ConfigurationNode src) { }
            @Modified void addChild(@Independent(absent = true) @Modified HierarchicalConfiguration.Node node) { }
            @Independent(absent = true) @NotModified HierarchicalConfiguration.Node getParent() { return null; }
            @NotModified boolean hasChildren() { return false; }
            @Modified boolean remove(String name) { return false; }
            @Modified boolean remove(@Independent @Modified HierarchicalConfiguration.Node child) { return false; }
            @Modified void setParent(@Independent(absent = true) @NotModified HierarchicalConfiguration.Node node) { }
            @Modified
            void visit(
                @Independent @Modified HierarchicalConfiguration.NodeVisitor visitor,
                @Independent @Modified ConfigurationKey key) { }
        }

        //public static class NodeVisitor
        @Immutable(hc = true)
        @Independent
        class NodeVisitor {
            NodeVisitor() { }
            @NotModified boolean terminate() { return false; }
            @Modified
            void visitAfterChildren(
                @Independent @NotModified HierarchicalConfiguration.Node node,
                @Independent @NotModified ConfigurationKey key) { }

            @Modified
            void visitBeforeChildren(
                @Independent @Modified HierarchicalConfiguration.Node node,
                @Independent @NotModified ConfigurationKey key) { }
        }
        HierarchicalConfiguration$() { }
        HierarchicalConfiguration$(@Independent @Modified HierarchicalConfiguration c) { }
        @Modified void addNodes(String key, @Independent @Modified Collection nodes) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }
        @Modified void clearTree(String key) { }
        //override from java.lang.Object, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }
        @Independent(hc = true) @Modified SubnodeConfiguration configurationAt(String key) { return null; }
        @Independent(hc = true) @Modified List configurationsAt(String key) { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }

        @UnmodifiableView @Independent(hc = true) @NotModified
        static ExpressionEngine getDefaultExpressionEngine() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified ExpressionEngine getExpressionEngine() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Iterator getKeys(String prefix) { return null; }
        @Modified int getMaxIndex(String key) { return 0; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Object getProperty(String key) { return null; }

        @Independent(absent = true) @NotModified @GetSet("root")
        HierarchicalConfiguration.Node getRoot() { return null; }
        @Independent(absent = true) @Modified ConfigurationNode getRootNode() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }

        @Modified
        static void setDefaultExpressionEngine(@Independent(hc = true) @NotModified ExpressionEngine engine) { }

        @Modified @GetSet("expressionEngine")
        void setExpressionEngine(@Independent(absent = true) @NotModified ExpressionEngine expressionEngine) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void setProperty(String key, @Independent @Modified Object value) { }
        @Modified void setRoot(@Independent(absent = true) @Modified HierarchicalConfiguration.Node node) { }
        @Modified void setRootNode(@Independent(absent = true) @Modified ConfigurationNode rootNode) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Configuration subset(String prefix) { return null; }
    }

    //public class HierarchicalConfigurationXMLReader extends ConfigurationXMLReader
    @Independent(absent = true)
    class HierarchicalConfigurationXMLReader$ {
        HierarchicalConfigurationXMLReader$() { }
        HierarchicalConfigurationXMLReader$(@Independent(absent = true) @Modified HierarchicalConfiguration config) { }
        @Independent(absent = true) @NotModified @GetSet("configuration")
        HierarchicalConfiguration getConfiguration() { return null; }

        //override from org.apache.commons.configuration.ConfigurationXMLReader
        @Independent(absent = true) @NotModified
        Configuration getParsedConfiguration() { return null; }

        @Modified @GetSet("configuration")
        void setConfiguration(@Independent(absent = true) @Modified HierarchicalConfiguration config) { }
    }

    //public class HierarchicalXMLConfiguration extends XMLConfiguration
    @Container
    @Independent(absent = true)
    class HierarchicalXMLConfiguration$ { HierarchicalXMLConfiguration$() { } }

    //public class INIConfiguration extends AbstractFileConfiguration
    @Independent(absent = true)
    class INIConfiguration$ {
        INIConfiguration$() { }
        @StaticSideEffects INIConfiguration$(String filename) { }
        @StaticSideEffects INIConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects INIConfiguration$(@Independent @NotModified URL url) { }
        @StaticSideEffects @Independent @Modified Set getSections() { return null; }
        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void load(@Independent @Modified Reader reader) { }

        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void save(@Independent @Modified Writer writer) { }
    }

    //public class JNDIConfiguration extends AbstractConfiguration
    @Independent(absent = true)
    class JNDIConfiguration$ {
        JNDIConfiguration$() { }
        JNDIConfiguration$(String prefix) { }
        JNDIConfiguration$(@Independent(absent = true) @Modified Context context) { }
        JNDIConfiguration$(@Independent(absent = true) @Modified Context context, String prefix) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }
        @Independent(absent = true) @Modified Context getBaseContext() { return null; }
        @Independent @NotModified @GetSet("context") Context getContext() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent @Modified
        Iterator getKeys(String prefix) { return null; }
        @NotModified @GetSet("prefix") String getPrefix() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }
        @Modified void setContext(@Independent(absent = true) @Modified Context context) { }
        @Modified void setPrefix(String prefix) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @NotModified
        void setProperty(String key, @Independent @NotModified Object value) { }
    }

    //public class MapConfiguration extends AbstractConfiguration implements Cloneable
    @Independent(absent = true)
    class MapConfiguration$ {
        MapConfiguration$(@Independent(absent = true) @Modified Map map) { }
        //override from java.lang.Object, org.apache.commons.configuration.event.EventSource
        @Independent @Modified
        protected Object clone() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @NotModified
        boolean containsKey(String key) { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(hc = true) @NotModified
        Iterator getKeys() { return null; }
        @Independent(absent = true) @NotModified @GetSet("map") Map getMap() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(hc = true) @NotModified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @NotModified
        boolean isEmpty() { return false; }
    }

    //public class PropertiesConfiguration extends AbstractFileConfiguration
    @Independent(absent = true)
    class PropertiesConfiguration$ {
        //public static class PropertiesReader extends LineNumberReader
        @Container
        @Independent(absent = true)
        class PropertiesReader {
            PropertiesReader(@Independent @NotModified Reader reader) { }
            PropertiesReader(@Independent @NotModified Reader reader, char listDelimiter) { }
            @Independent(absent = true) @NotModified @GetSet("commentLines") List getCommentLines() { return null; }
            @NotModified @GetSet("propertyName") String getPropertyName() { return null; }
            @NotModified @GetSet("propertyValue") String getPropertyValue() { return null; }
            @Modified boolean nextProperty() { return false; }
            @UnmodifiableView @Modified String readProperty() { return null; }
        }

        //public static class PropertiesWriter extends FilterWriter
        @FinalFields
        @Container
        @Independent
        class PropertiesWriter {
            PropertiesWriter(@Independent(absent = true) @NotModified Writer writer, char delimiter) { }
            @Modified void writeComment(String comment) { }
            @Modified void writeProperty(String key, @Independent @NotModified Object value) { }
            @Modified
            void writeProperty(String key, @Independent @NotModified Object value, boolean forceSingleLine) { }
            @Modified void writeProperty(String key, @Independent @NotModified List values) { }
            @Modified void writeln(String s) { }
        }
        PropertiesConfiguration$() { }
        @StaticSideEffects PropertiesConfiguration$(String fileName) { }
        @StaticSideEffects PropertiesConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects PropertiesConfiguration$(@Independent @NotModified URL url) { }
        //override from java.lang.Object, org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.BaseConfiguration, org.apache.commons.configuration.event.EventSource
        @Independent(hc = true) @Modified
        protected Object clone() { return null; }
        @UnmodifiableView @Modified String getHeader() { return null; }
        @UnmodifiableView @NotModified static String getInclude() { return null; }
        @NotModified @GetSet("includesAllowed") boolean getIncludesAllowed() { return false; }
        @Independent(absent = true) @Modified PropertiesConfigurationLayout getLayout() { return null; }
        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load(@Independent @Modified Reader in) { }

        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void save(@Independent @Modified Writer writer) { }

        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void setBasePath(String basePath) { }
        @Modified void setHeader(String header) { }
        @Modified static void setInclude(String inc) { }
        @Modified void setLayout(@Independent(absent = true) @Modified PropertiesConfigurationLayout layout) { }
    }

    //public class PropertiesConfigurationLayout implements ConfigurationListener
    @Independent(absent = true)
    class PropertiesConfigurationLayout$ {
        PropertiesConfigurationLayout$(@Independent(absent = true) @Modified PropertiesConfiguration config) { }
        PropertiesConfigurationLayout$(
            @Independent(absent = true) @Modified PropertiesConfiguration config,
            @Independent(hc = true) @NotModified PropertiesConfigurationLayout c) { }

        //override from org.apache.commons.configuration.event.ConfigurationListener
        @Modified
        void configurationChanged(@Independent @NotModified ConfigurationEvent event) { }
        @Modified int getBlancLinesBefore(String key) { return 0; }
        @UnmodifiableView @Modified String getCanonicalComment(String key, boolean commentChar) { return null; }
        @UnmodifiableView @NotModified String getCanonicalHeaderComment(boolean commentChar) { return null; }
        @UnmodifiableView @Modified String getComment(String key) { return null; }
        @Independent(absent = true) @NotModified @GetSet("configuration")
        PropertiesConfiguration getConfiguration() { return null; }
        @NotModified @GetSet("headerComment") String getHeaderComment() { return null; }
        @Independent(absent = true) @NotModified Set getKeys() { return null; }
        @NotModified @GetSet("forceSingleLine") boolean isForceSingleLine() { return false; }
        @Modified boolean isSingleLine(String key) { return false; }
        @StaticSideEffects @Modified void load(@Independent @Modified Reader in) { }
        @StaticSideEffects @Modified void save(@Independent @Modified Writer out) { }
        @Modified void setBlancLinesBefore(String key, int number) { }
        @Modified void setComment(String key, String comment) { }
        @Modified @GetSet("forceSingleLine") void setForceSingleLine(boolean f) { }
        @Modified @GetSet("headerComment") void setHeaderComment(String comment) { }
        @Modified void setSingleLine(String key, boolean f) { }
    }

    //public final class PropertyConverter
    @Immutable(hc = true)
    @Independent
    class PropertyConverter$ {
        @UnmodifiableView @NotModified static String escapeDelimiters(String s, char delimiter) { return null; }
        @UnmodifiableView @Independent @NotModified
        static Object interpolate(
            @Independent(dependentReturnValue = true) @NotModified Object value,
            @Independent @Modified AbstractConfiguration config) { return null; }
        @Independent @NotModified static List split(String s, char delimiter) { return null; }
        @UnmodifiableView @Independent @NotModified
        static BigDecimal toBigDecimal(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static BigInteger toBigInteger(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Boolean toBoolean(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Byte toByte(@Independent @NotModified Object value) { return null; }

        @Independent @NotModified
        static Calendar toCalendar(@Independent(dependentReturnValue = true) @NotModified Object value, String format) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Color toColor(@Independent @NotModified Object value) { return null; }

        @Independent @NotModified
        static Date toDate(@Independent(dependentReturnValue = true) @NotModified Object value, String format) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Double toDouble(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Float toFloat(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Integer toInteger(@Independent @NotModified Object value) { return null; }

        @Independent @NotModified
        static Iterator toIterator(@Independent(dependentReturnValue = true) @Modified Object value, char delimiter) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Locale toLocale(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Long toLong(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static Short toShort(@Independent @NotModified Object value) { return null; }

        @UnmodifiableView @Independent @NotModified
        static URL toURL(@Independent @NotModified Object value) { return null; }
    }

    //public class StrictConfigurationComparator implements ConfigurationComparator
    @Immutable(hc = true)
    @Independent
    class StrictConfigurationComparator$ {
        StrictConfigurationComparator$() { }
        //override from org.apache.commons.configuration.ConfigurationComparator
        @NotModified
        boolean compare(@Independent @Modified Configuration a, @Independent @Modified Configuration b) { return false; }
    }

    //public class SubnodeConfiguration extends HierarchicalConfiguration
    @Independent(absent = true)
    class SubnodeConfiguration$ {
        SubnodeConfiguration$(
            @Independent(absent = true) @Modified HierarchicalConfiguration parent,
            @Independent(absent = true) @Modified ConfigurationNode root) { }

        @Independent(absent = true) @NotModified @GetSet("parent")
        HierarchicalConfiguration getParent() { return null; }
    }

    //public class SubsetConfiguration extends AbstractConfiguration
    @Independent(absent = true)
    class SubsetConfiguration$ {
        SubsetConfiguration$(@Independent(absent = true) @Modified Configuration parent, String prefix) { }
        SubsetConfiguration$(
            @Independent(absent = true) @Modified Configuration parent,
            String prefix,
            String delimiter) { }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified
        void addPropertyDirect(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clearProperty(String key) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean containsKey(String key) { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Iterator getKeys() { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Iterator getKeys(String prefix) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @NotModified @GetSet("listDelimiter")
        char getListDelimiter() { return '\0'; }
        @Independent(absent = true) @NotModified @GetSet("parent") Configuration getParent() { return null; }
        @NotModified @GetSet("prefix") String getPrefix() { return null; }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @UnmodifiableView @Independent @Modified
        Object getProperty(String key) { return null; }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @NotModified @GetSet("delimiterParsingDisabled")
        boolean isDelimiterParsingDisabled() { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        boolean isEmpty() { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @NotModified @GetSet("throwExceptionOnMissing")
        boolean isThrowExceptionOnMissing() { return false; }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified @GetSet("delimiterParsingDisabled")
        void setDelimiterParsingDisabled(boolean delimiterParsingDisabled) { }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified @GetSet("listDelimiter")
        void setListDelimiter(char delim) { }
        @Modified @GetSet("prefix") void setPrefix(String prefix) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void setProperty(String key, @Independent @Modified Object value) { }

        //override from org.apache.commons.configuration.AbstractConfiguration
        @Modified @GetSet("throwExceptionOnMissing")
        void setThrowExceptionOnMissing(boolean throwExceptionOnMissing) { }

        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Independent(absent = true) @Modified
        Configuration subset(String prefix) { return null; }
    }

    //public class SystemConfiguration extends MapConfiguration
    @Container
    @Independent(absent = true)
    class SystemConfiguration$ { SystemConfiguration$() { } }

    //public class XMLConfiguration extends AbstractHierarchicalFileConfiguration
    @Independent(absent = true)
    class XMLConfiguration$ {
        XMLConfiguration$() { }
        @StaticSideEffects XMLConfiguration$(String fileName) { }
        @StaticSideEffects XMLConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects XMLConfiguration$(@Independent @NotModified URL url) { }
        XMLConfiguration$(@Independent @NotModified HierarchicalConfiguration c) { }
        //override from org.apache.commons.configuration.AbstractConfiguration, org.apache.commons.configuration.Configuration
        @Modified
        void clear() { }

        //override from java.lang.Object, org.apache.commons.configuration.HierarchicalConfiguration, org.apache.commons.configuration.event.EventSource
        @Independent @Modified
        protected Object clone() { return null; }
        @Independent(absent = true) @NotModified @GetSet("document") Document getDocument() { return null; }
        @Independent(absent = true) @NotModified @GetSet("documentBuilder")
        DocumentBuilder getDocumentBuilder() { return null; }
        @NotModified @GetSet("publicID") String getPublicID() { return null; }
        @UnmodifiableView @NotModified String getRootElementName() { return null; }
        @NotModified @GetSet("systemID") String getSystemID() { return null; }
        @Modified void initProperties(@Independent @Modified Document document, boolean elemRefs) { }
        @NotModified @GetSet("validating") boolean isValidating() { return false; }
        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load(@Independent(absent = true) @Modified InputStream in) { }

        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @StaticSideEffects @Modified
        void load(@Independent @Modified Reader in) { }

        //override from org.apache.commons.configuration.AbstractHierarchicalFileConfiguration, org.apache.commons.configuration.FileConfiguration
        @Modified
        void save(@Independent @Modified Writer writer) { }

        @Modified @GetSet("documentBuilder")
        void setDocumentBuilder(@Independent(absent = true) @Modified DocumentBuilder documentBuilder) { }
        @Modified @GetSet("publicID") void setPublicID(String publicID) { }
        @Modified void setRootElementName(String name) { }
        @Modified @GetSet("systemID") void setSystemID(String systemID) { }
        @Modified @GetSet("validating") void setValidating(boolean validating) { }
    }

    //public class XMLPropertiesConfiguration extends PropertiesConfiguration
    @Independent(absent = true)
    class XMLPropertiesConfiguration$ {
        XMLPropertiesConfiguration$() { }
        @StaticSideEffects XMLPropertiesConfiguration$(String fileName) { }
        @StaticSideEffects XMLPropertiesConfiguration$(@Independent @NotModified File file) { }
        @StaticSideEffects XMLPropertiesConfiguration$(@Independent @NotModified URL url) { }
        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration, org.apache.commons.configuration.PropertiesConfiguration
        @Modified
        void load(@Independent @Modified Reader in) { }

        //override from org.apache.commons.configuration.AbstractFileConfiguration, org.apache.commons.configuration.FileConfiguration, org.apache.commons.configuration.PropertiesConfiguration
        @StaticSideEffects @Modified
        void save(@Independent @Modified Writer out) { }
    }
}
