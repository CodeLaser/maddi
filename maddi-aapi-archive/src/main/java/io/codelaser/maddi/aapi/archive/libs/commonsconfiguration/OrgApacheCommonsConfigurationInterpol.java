package io.codelaser.maddi.aapi.archive.libs.commonsconfiguration;
import java.util.Set;
import org.apache.commons.lang.text.StrLookup;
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
public class OrgApacheCommonsConfigurationInterpol {
    public static final String PACKAGE_NAME = "org.apache.commons.configuration.interpol";
    //public class ConfigurationInterpolator extends StrLookup
    @Independent(absent = true)
    class ConfigurationInterpolator$ {
        static final String PREFIX_CONSTANTS = null;
        static final String PREFIX_SYSPROPERTIES = null;
        ConfigurationInterpolator$() { }
        @Modified static boolean deregisterGlobalLookup(String prefix) { return false; }
        @Modified boolean deregisterLookup(String prefix) { return false; }
        @Independent(absent = true) @NotModified @GetSet("defaultLookup") StrLookup getDefaultLookup() { return null; }
        //override from org.apache.commons.lang.text.StrLookup
        @UnmodifiableView @Modified
        String lookup(String var) { return null; }
        @Independent(absent = true) @NotModified Set prefixSet() { return null; }
        @Modified
        static void registerGlobalLookup(String prefix, @Independent(absent = true) @NotModified StrLookup lookup) { }
        @Modified void registerLookup(String prefix, @Independent(absent = true) @NotModified StrLookup lookup) { }
        @Modified @GetSet("defaultLookup")
        void setDefaultLookup(@Independent(absent = true) @Modified StrLookup defaultLookup) { }
    }

    //public class ConstantLookup extends StrLookup
    @FinalFields
    @Container
    @Independent(absent = true)
    class ConstantLookup$ {
        ConstantLookup$() { }
        @Modified static void clear() { }
        //override from org.apache.commons.lang.text.StrLookup
        @UnmodifiableView @Modified
        String lookup(String var) { return null; }
    }
}
