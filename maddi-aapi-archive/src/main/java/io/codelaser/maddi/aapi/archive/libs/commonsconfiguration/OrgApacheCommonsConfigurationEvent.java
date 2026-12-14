package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.util.Collection;
import org.apache.commons.configuration.event.*;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgApacheCommonsConfigurationEvent {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.event";
    //public class ConfigurationErrorEvent extends ConfigurationEvent
    @FinalFields
    @Independent(absent = true)
    class ConfigurationErrorEvent$ {
        ConfigurationErrorEvent$(
            @Independent @NotModified Object source,
            int type,
            String propertyName,
            @Independent(hc = true) @NotModified Object propertyValue,
            @Independent(absent = true) @Modified Throwable cause) { }
        @Independent(absent = true) @NotModified @GetSet("cause") Throwable getCause() { return null; }
    }

    //public interface ConfigurationErrorListener
    @FinalFields
    @Independent(absent = true)
    class ConfigurationErrorListener$ {
        @Modified void configurationError(@Independent(absent = true) @Modified ConfigurationErrorEvent arg0) { }
    }

    //public class ConfigurationEvent extends EventObject
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConfigurationEvent$ {
        ConfigurationEvent$(
            @Independent @NotModified Object source,
            int type,
            String propertyName,
            @Independent(hc = true) @NotModified Object propertyValue,
            boolean beforeUpdate) { }
        @NotModified @GetSet("propertyName") String getPropertyName() { return null; }
        @Independent(hc = true) @NotModified @GetSet("propertyValue") Object getPropertyValue() { return null; }
        @NotModified @GetSet("type") int getType() { return 0; }
        @NotModified @GetSet("beforeUpdate") boolean isBeforeUpdate() { return false; }
    }

    //public interface ConfigurationListener
    @FinalFields
    @Container
    @Independent
    class ConfigurationListener$ {
        @Modified void configurationChanged(@Independent @NotModified ConfigurationEvent arg0) { }
    }

    //public class EventSource
    @Independent(absent = true)
    class EventSource$ {
        EventSource$() { }
        @Modified void addConfigurationListener(@Independent(absent = true) @NotModified ConfigurationListener l) { }
        @Modified void addErrorListener(@Independent(absent = true) @NotModified ConfigurationErrorListener l) { }
        @Modified void clearConfigurationListeners() { }
        @Modified void clearErrorListeners() { }
        @UnmodifiableView @Independent(hc = true) @NotModified Collection getConfigurationListeners() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified Collection getErrorListeners() { return null; }
        @NotModified boolean isDetailEvents() { return false; }
        @Modified
        boolean removeConfigurationListener(@Independent @NotModified ConfigurationListener l) { return false; }
        @Modified boolean removeErrorListener(@Independent @NotModified ConfigurationErrorListener l) { return false; }
        @Modified void setDetailEvents(boolean enable) { }
    }
}
