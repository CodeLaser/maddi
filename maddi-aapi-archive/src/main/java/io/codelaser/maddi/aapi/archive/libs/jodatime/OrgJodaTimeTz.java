package io.codelaser.maddi.aapi.archive.libs.jodatime;
import java.io.*;
import java.util.*;
import org.joda.time.DateTimeZone;
import org.joda.time.tz.CachedDateTimeZone;
import org.joda.time.tz.DateTimeZoneBuilder;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Fluent;
import io.codelaser.maddi.annotation.Identity;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.NotNull;
import io.codelaser.maddi.annotation.Nullable;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.rare.StaticSideEffects;
import io.codelaser.maddi.annotation.type.UtilityClass;
@Independent(absent = true)
public class OrgJodaTimeTz {
    public static final String PACKAGE_NAME = "org.joda.time.tz";
    //public class CachedDateTimeZone extends DateTimeZone
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class CachedDateTimeZone$ {
        //override from java.lang.Object, org.joda.time.DateTimeZone
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @Independent @NotModified
        static CachedDateTimeZone forZone(@Independent @NotModified DateTimeZone arg0) { return null; }

        //override from org.joda.time.DateTimeZone
        @UnmodifiableView @NotModified
        String getNameKey(long arg0) { return null; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        int getOffset(long arg0) { return 0; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        int getStandardOffset(long arg0) { return 0; }
        @Independent(hc = true) @NotModified @GetSet("iZone") DateTimeZone getUncachedZone() { return null; }
        //override from java.lang.Object, org.joda.time.DateTimeZone
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        boolean isFixed() { return false; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        long nextTransition(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        long previousTransition(long arg0) { return 0L; }
    }

    //public class DateTimeZoneBuilder
    @FinalFields
    @Independent
    class DateTimeZoneBuilder$ {
        DateTimeZoneBuilder$() { }
        @Fluent @Independent @Modified
        DateTimeZoneBuilder addCutover(int arg0, char arg1, int arg2, int arg3, int arg4, boolean arg5, int arg6) {
            return null;
        }

        @Fluent @Independent @Modified
        DateTimeZoneBuilder addRecurringSavings(
            String arg0,
            int arg1,
            int arg2,
            int arg3,
            char arg4,
            int arg5,
            int arg6,
            int arg7,
            boolean arg8,
            int arg9) { return null; }

        @Independent @NotModified
        static DateTimeZone readFrom(@Independent @Modified DataInput arg0, String arg1) { return null; }

        @Independent @NotModified
        static DateTimeZone readFrom(@Independent @Modified InputStream arg0, String arg1) { return null; }
        @Fluent @Independent @Modified DateTimeZoneBuilder setFixedSavings(String arg0, int arg1) { return null; }
        @Fluent @Independent @Modified DateTimeZoneBuilder setStandardOffset(int arg0) { return null; }
        @Independent @Modified DateTimeZone toDateTimeZone(String arg0, boolean arg1) { return null; }
        @Modified void writeTo(String arg0, @Independent @Modified DataOutput arg1) { }
        @Modified void writeTo(String arg0, @Independent @Modified OutputStream arg1) { }
    }

    //public class DefaultNameProvider implements NameProvider
    @FinalFields
    @Container
    @Independent
    class DefaultNameProvider$ {
        DefaultNameProvider$() { }
        //override from org.joda.time.tz.NameProvider
        @UnmodifiableView @NotModified
        String getName(@Independent @NotModified Locale arg0, String arg1, String arg2) { return null; }

        @UnmodifiableView @NotModified
        String getName(@Independent @NotModified Locale arg0, String arg1, String arg2, boolean arg3) { return null; }

        //override from org.joda.time.tz.NameProvider
        @UnmodifiableView @NotModified
        String getShortName(@Independent @NotModified Locale arg0, String arg1, String arg2) { return null; }

        @UnmodifiableView @NotModified
        String getShortName(@Independent @NotModified Locale arg0, String arg1, String arg2, boolean arg3) { return null; }
    }

    //public final class FixedDateTimeZone extends DateTimeZone
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class FixedDateTimeZone$ {
        FixedDateTimeZone$(String arg0, String arg1, int arg2, int arg3) { }
        //override from java.lang.Object, org.joda.time.DateTimeZone
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DateTimeZone
        @NotModified @GetSet("iNameKey")
        String getNameKey(long arg0) { return null; }

        //override from org.joda.time.DateTimeZone
        @NotModified @GetSet("iWallOffset")
        int getOffset(long arg0) { return 0; }

        //override from org.joda.time.DateTimeZone
        @NotModified @GetSet("iWallOffset")
        int getOffsetFromLocal(long arg0) { return 0; }

        //override from org.joda.time.DateTimeZone
        @NotModified @GetSet("iStandardOffset")
        int getStandardOffset(long arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.DateTimeZone
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DateTimeZone
        @NotModified
        boolean isFixed() { return false; }

        //override from org.joda.time.DateTimeZone
        @Identity @NotModified
        long nextTransition(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeZone
        @Identity @NotModified
        long previousTransition(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeZone
        @Independent @NotModified
        TimeZone toTimeZone() { return null; }
    }

    //public interface NameProvider
    @FinalFields
    @Container
    @Independent
    class NameProvider$ {
        @UnmodifiableView @NotModified
        String getName(@Independent @NotModified Locale arg0, String arg1, String arg2) { return null; }

        @UnmodifiableView @NotModified
        String getShortName(@Independent @NotModified Locale arg0, String arg1, String arg2) { return null; }
    }

    //public interface Provider
    @FinalFields
    @Container
    @Independent(absent = true)
    class Provider$ {
        @Independent(absent = true) @NotModified Set<String> getAvailableIDs() { return null; }
        @Independent(absent = true) @NotModified DateTimeZone getZone(String arg0) { return null; }
    }

    //public final class UTCProvider implements Provider
    @FinalFields
    @Container
    @Independent(absent = true)
    class UTCProvider$ {
        UTCProvider$() { }
        //override from org.joda.time.tz.Provider
        @Independent(absent = true) @NotModified
        Set<String> getAvailableIDs() { return null; }

        //override from org.joda.time.tz.Provider
        @Independent @NotModified
        DateTimeZone getZone(String arg0) { return null; }
    }

    //public class ZoneInfoCompiler
    @Independent(absent = true)
    class ZoneInfoCompiler$ {
        ZoneInfoCompiler$() { }
        @Independent(absent = true) @Modified
        Map<String, DateTimeZone> compile(@Independent @NotModified File arg0, @Independent @NotModified File[] arg1) {
            return null;
        }
        @StaticSideEffects @Modified static void main(@Independent @NotModified String[] arg0) { }
        @Modified void parseDataFile(@Independent @Modified BufferedReader arg0, boolean arg1) { }
    }

    //public class ZoneInfoLogger
    @Container
    @Independent(absent = true)
    class ZoneInfoLogger$ {
        ZoneInfoLogger$() { }
        @StaticSideEffects @Modified static void set(boolean arg0) { }
        @NotModified static boolean verbose() { return false; }
    }

    //public class ZoneInfoProvider implements Provider
    @FinalFields
    @Container
    @Independent(absent = true)
    class ZoneInfoProvider$ {
        ZoneInfoProvider$() { }
        ZoneInfoProvider$(String arg0) { }
        ZoneInfoProvider$(String arg0, @Independent(absent = true) @NotModified ClassLoader arg1) { }
        ZoneInfoProvider$(@Independent(hc = true) @NotModified File arg0) { }
        //override from org.joda.time.tz.Provider
        @Independent(absent = true) @NotModified @GetSet("iZoneInfoKeys")
        Set<String> getAvailableIDs() { return null; }

        //override from org.joda.time.tz.Provider
        @Independent(absent = true) @NotModified
        DateTimeZone getZone(String arg0) { return null; }
    }
}
