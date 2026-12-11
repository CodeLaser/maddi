package io.codelaser.maddi.aapi.archive.libs.jodatime;
import org.joda.time.*;
import org.joda.time.convert.*;
import org.joda.time.format.DateTimeFormatter;
import io.codelaser.maddi.annotation.Container;
import io.codelaser.maddi.annotation.FinalFields;
import io.codelaser.maddi.annotation.Identity;
import io.codelaser.maddi.annotation.Immutable;
import io.codelaser.maddi.annotation.ImmutableContainer;
import io.codelaser.maddi.annotation.Independent;
import io.codelaser.maddi.annotation.Modified;
import io.codelaser.maddi.annotation.NotModified;
import io.codelaser.maddi.annotation.UnmodifiableView;
import io.codelaser.maddi.annotation.method.GetSet;
import io.codelaser.maddi.annotation.type.UtilityClass;
@Independent(absent = true)
public class OrgJodaTimeConvert {
    public static final String PACKAGE_NAME = "org.joda.time.convert";
    //public abstract class AbstractConverter implements Converter
    @Immutable(hc = true)
    @Independent
    class AbstractConverter$ {
        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return null;
        }

        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) {
            return null;
        }

        @NotModified
        long getInstantMillis(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return 0L;
        }

        @Independent @NotModified
        int[] getPartialValues(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2) { return null; }

        @Independent @NotModified
        int[] getPartialValues(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2,
            @Independent @NotModified DateTimeFormatter arg3) { return null; }
        @Independent @NotModified PeriodType getPeriodType(@Independent @NotModified Object arg0) { return null; }
        @NotModified
        boolean isReadableInterval(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return false;
        }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public interface Converter
    @ImmutableContainer(hc = true)
    @Independent
    class Converter$ { @NotModified Class<?> getSupportedType() { return null; } }

    //public final class ConverterManager
    @Container
    @Independent(hc = true)
    class ConverterManager$ {
        @UnmodifiableView @Independent @Modified
        DurationConverter addDurationConverter(@Independent(hc = true) @NotModified DurationConverter arg0) {
            return null;
        }

        @UnmodifiableView @Independent @Modified
        InstantConverter addInstantConverter(@Independent(hc = true) @NotModified InstantConverter arg0) { return null; }

        @UnmodifiableView @Independent @Modified
        IntervalConverter addIntervalConverter(@Independent(hc = true) @NotModified IntervalConverter arg0) {
            return null;
        }

        @UnmodifiableView @Independent @Modified
        PartialConverter addPartialConverter(@Independent(hc = true) @NotModified PartialConverter arg0) { return null; }

        @UnmodifiableView @Independent @Modified
        PeriodConverter addPeriodConverter(@Independent(hc = true) @NotModified PeriodConverter arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @Modified
        DurationConverter getDurationConverter(@Independent @NotModified Object arg0) { return null; }
        @Independent @NotModified DurationConverter[] getDurationConverters() { return null; }
        @Independent(absent = true) @NotModified static ConverterManager getInstance() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified
        InstantConverter getInstantConverter(@Independent @NotModified Object arg0) { return null; }
        @Independent @NotModified InstantConverter[] getInstantConverters() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified
        IntervalConverter getIntervalConverter(@Independent @NotModified Object arg0) { return null; }
        @Independent @NotModified IntervalConverter[] getIntervalConverters() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified
        PartialConverter getPartialConverter(@Independent @NotModified Object arg0) { return null; }
        @Independent @NotModified PartialConverter[] getPartialConverters() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified
        PeriodConverter getPeriodConverter(@Independent @NotModified Object arg0) { return null; }
        @Independent @NotModified PeriodConverter[] getPeriodConverters() { return null; }
        @UnmodifiableView @Independent(hc = true) @Modified
        DurationConverter removeDurationConverter(@Independent @NotModified DurationConverter arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @Modified
        InstantConverter removeInstantConverter(@Independent @NotModified InstantConverter arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @Modified
        IntervalConverter removeIntervalConverter(@Independent @NotModified IntervalConverter arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @Modified
        PartialConverter removePartialConverter(@Independent @NotModified PartialConverter arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @Modified
        PeriodConverter removePeriodConverter(@Independent @NotModified PeriodConverter arg0) { return null; }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public interface DurationConverter implements Converter
    @ImmutableContainer(hc = true)
    @Independent
    class DurationConverter$ { @NotModified long getDurationMillis(@Independent @NotModified Object arg0) { return 0L; } }

    //public interface InstantConverter implements Converter
    @Immutable(hc = true)
    @Independent
    class InstantConverter$ {
        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return null;
        }

        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) {
            return null;
        }

        @NotModified
        long getInstantMillis(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return 0L;
        }
    }

    //public interface IntervalConverter implements Converter
    @Immutable(hc = true)
    @Independent
    class IntervalConverter$ {
        @NotModified
        boolean isReadableInterval(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return false;
        }

        @NotModified
        void setInto(
            @Independent @Modified ReadWritableInterval arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2) { }
    }

    //public interface PartialConverter implements Converter
    @Immutable(hc = true)
    @Independent
    class PartialConverter$ {
        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) {
            return null;
        }

        @Independent @NotModified
        Chronology getChronology(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) {
            return null;
        }

        @Independent @NotModified
        int[] getPartialValues(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2) { return null; }

        @Independent @NotModified
        int[] getPartialValues(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2,
            @Independent @NotModified DateTimeFormatter arg3) { return null; }
    }

    //public interface PeriodConverter implements Converter
    @Immutable(hc = true)
    @Independent
    class PeriodConverter$ {
        @Independent @NotModified PeriodType getPeriodType(@Independent @NotModified Object arg0) { return null; }
        @NotModified
        void setInto(
            @Independent @Modified ReadWritablePeriod arg0,
            @Independent @NotModified Object arg1,
            @Independent @NotModified Chronology arg2) { }
    }
}
