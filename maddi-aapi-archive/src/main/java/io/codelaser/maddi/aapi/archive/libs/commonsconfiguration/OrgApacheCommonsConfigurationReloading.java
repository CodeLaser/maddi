package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import org.apache.commons.configuration.FileConfiguration;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
@Independent(absent = true)
public class OrgApacheCommonsConfigurationReloading {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.reloading";
    //public class FileChangedReloadingStrategy implements ReloadingStrategy
    @Container
    @Independent(absent = true)
    class FileChangedReloadingStrategy$ {
        FileChangedReloadingStrategy$() { }
        @NotModified @GetSet("refreshDelay") long getRefreshDelay() { return 0L; }
        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified
        void init() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified
        void reloadingPerformed() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified
        boolean reloadingRequired() { return false; }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified @GetSet("configuration")
        void setConfiguration(@Independent(absent = true) @NotModified FileConfiguration configuration) { }
        @Modified @GetSet("refreshDelay") void setRefreshDelay(long refreshDelay) { }
    }

    //public class InvariantReloadingStrategy implements ReloadingStrategy
    @ImmutableContainer(hc = true)
    @Independent
    class InvariantReloadingStrategy$ {
        InvariantReloadingStrategy$() { }
        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified
        void init() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified
        void reloadingPerformed() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified
        boolean reloadingRequired() { return false; }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified
        void setConfiguration(@Independent @NotModified FileConfiguration configuration) { }
    }

    //public class ManagedReloadingStrategy implements ReloadingStrategy, ManagedReloadingStrategyMBean
    @Independent(absent = true)
    class ManagedReloadingStrategy$ {
        ManagedReloadingStrategy$() { }
        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified
        void init() { }

        //override from org.apache.commons.configuration.reloading.ManagedReloadingStrategyMBean
        @Modified
        void refresh() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified
        void reloadingPerformed() { }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @NotModified @GetSet("reloadingRequired")
        boolean reloadingRequired() { return false; }

        //override from org.apache.commons.configuration.reloading.ReloadingStrategy
        @Modified @GetSet("configuration")
        void setConfiguration(@Independent(absent = true) @Modified FileConfiguration configuration) { }
    }

    //public interface ManagedReloadingStrategyMBean
    @FinalFields
    @Container
    @Independent
    class ManagedReloadingStrategyMBean$ { @Modified void refresh() { } }

    //public interface ReloadingStrategy
    @FinalFields
    @Independent
    class ReloadingStrategy$ {
        @Modified void init() { }
        @Modified void reloadingPerformed() { }
        @Modified boolean reloadingRequired() { return false; }
        @Modified void setConfiguration(@Independent(absent = true) @Modified FileConfiguration arg0) { }
    }
}
