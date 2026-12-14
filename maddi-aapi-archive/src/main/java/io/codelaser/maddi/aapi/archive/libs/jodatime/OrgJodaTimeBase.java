package io.codelaser.maddi.aapi.archive.libs.jodatime;
import java.util.*;
import org.joda.time.*;
import org.joda.time.base.BaseSingleFieldPeriod;
import org.joda.time.format.DateTimeFormatter;
import org.joda.time.format.PeriodFormatter;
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
public class OrgJodaTimeBase {
    public static final String PACKAGE_NAME = "org.joda.time.base";
    //public abstract class AbstractDateTime extends AbstractInstant implements ReadableDateTime
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractDateTime$ {
        //override from org.joda.time.ReadableInstant, org.joda.time.base.AbstractInstant
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getCenturyOfEra() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getDayOfMonth() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getDayOfWeek() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getDayOfYear() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getEra() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getHourOfDay() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getMillisOfDay() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getMillisOfSecond() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getMinuteOfDay() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getMinuteOfHour() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getMonthOfYear() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getSecondOfDay() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getSecondOfMinute() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getWeekOfWeekyear() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getWeekyear() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getYear() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getYearOfCentury() { return 0; }

        //override from org.joda.time.ReadableDateTime
        @NotModified
        int getYearOfEra() { return 0; }
        @Independent @NotModified Calendar toCalendar(@Independent @NotModified Locale arg0) { return null; }
        @Independent @NotModified GregorianCalendar toGregorianCalendar() { return null; }
        //override from java.lang.Object, org.joda.time.ReadableInstant, org.joda.time.base.AbstractInstant
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.ReadableDateTime
        @UnmodifiableView @NotModified
        String toString(String arg0) { return null; }

        //override from org.joda.time.ReadableDateTime
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
    }

    //public abstract class AbstractDuration implements ReadableDuration
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent
    class AbstractDuration$ {
        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified ReadableDuration arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadableDuration
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from java.lang.Object, org.joda.time.ReadableDuration
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.ReadableDuration
        @NotModified
        boolean isEqual(@Independent @NotModified ReadableDuration arg0) { return false; }

        //override from org.joda.time.ReadableDuration
        @NotModified
        boolean isLongerThan(@Independent @NotModified ReadableDuration arg0) { return false; }

        //override from org.joda.time.ReadableDuration
        @NotModified
        boolean isShorterThan(@Independent @NotModified ReadableDuration arg0) { return false; }

        //override from org.joda.time.ReadableDuration
        @Independent @NotModified
        Duration toDuration() { return null; }

        //override from org.joda.time.ReadableDuration
        @Independent @NotModified
        Period toPeriod() { return null; }

        //override from java.lang.Object, org.joda.time.ReadableDuration
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class AbstractInstant implements ReadableInstant
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractInstant$ {
        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified ReadableInstant arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadableInstant
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @NotModified int get(@Independent @NotModified DateTimeField arg0) { return 0; }
        //override from org.joda.time.ReadableInstant
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }

        //override from org.joda.time.ReadableInstant
        @Independent @NotModified
        DateTimeZone getZone() { return null; }

        //override from java.lang.Object, org.joda.time.ReadableInstant
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAfter(long arg0) { return false; }
        //override from org.joda.time.ReadableInstant
        @NotModified
        boolean isAfter(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isAfterNow() { return false; }
        @NotModified boolean isBefore(long arg0) { return false; }
        //override from org.joda.time.ReadableInstant
        @NotModified
        boolean isBefore(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isBeforeNow() { return false; }
        @NotModified boolean isEqual(long arg0) { return false; }
        //override from org.joda.time.ReadableInstant
        @NotModified
        boolean isEqual(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isEqualNow() { return false; }
        //override from org.joda.time.ReadableInstant
        @NotModified
        boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @Independent @NotModified Date toDate() { return null; }
        @Independent @NotModified DateTime toDateTime() { return null; }
        @Independent(absent = true) @NotModified
        DateTime toDateTime(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified DateTime toDateTime(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(absent = true) @NotModified DateTime toDateTimeISO() { return null; }
        //override from org.joda.time.ReadableInstant
        @UnmodifiableView @Independent @NotModified
        Instant toInstant() { return null; }
        @Independent @NotModified MutableDateTime toMutableDateTime() { return null; }
        @Independent @NotModified
        MutableDateTime toMutableDateTime(@Independent @NotModified Chronology arg0) { return null; }

        @Independent @NotModified
        MutableDateTime toMutableDateTime(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified MutableDateTime toMutableDateTimeISO() { return null; }
        //override from java.lang.Object, org.joda.time.ReadableInstant
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        @UnmodifiableView @NotModified
        String toString(@Independent(absent = true) @NotModified DateTimeFormatter arg0) { return null; }
    }

    //public abstract class AbstractInterval implements ReadableInterval
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractInterval$ {
        @NotModified boolean contains(long arg0) { return false; }
        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean contains(@Independent @NotModified ReadableInstant arg0) { return false; }

        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean contains(@Independent @NotModified ReadableInterval arg0) { return false; }
        @NotModified boolean containsNow() { return false; }
        //override from java.lang.Object, org.joda.time.ReadableInterval
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.ReadableInterval
        @Independent(absent = true) @NotModified
        DateTime getEnd() { return null; }

        //override from org.joda.time.ReadableInterval
        @Independent(absent = true) @NotModified
        DateTime getStart() { return null; }

        //override from java.lang.Object, org.joda.time.ReadableInterval
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAfter(long arg0) { return false; }
        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean isAfter(@Independent @NotModified ReadableInstant arg0) { return false; }

        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean isAfter(@Independent @NotModified ReadableInterval arg0) { return false; }
        @NotModified boolean isAfterNow() { return false; }
        @NotModified boolean isBefore(long arg0) { return false; }
        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean isBefore(@Independent @NotModified ReadableInstant arg0) { return false; }

        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean isBefore(@Independent @NotModified ReadableInterval arg0) { return false; }
        @NotModified boolean isBeforeNow() { return false; }
        @NotModified boolean isEqual(@Independent @NotModified ReadableInterval arg0) { return false; }
        //override from org.joda.time.ReadableInterval
        @NotModified
        boolean overlaps(@Independent @NotModified ReadableInterval arg0) { return false; }

        //override from org.joda.time.ReadableInterval
        @Independent @NotModified
        Duration toDuration() { return null; }

        //override from org.joda.time.ReadableInterval
        @NotModified
        long toDurationMillis() { return 0L; }

        //override from org.joda.time.ReadableInterval
        @Independent(absent = true) @NotModified
        Interval toInterval() { return null; }

        //override from org.joda.time.ReadableInterval
        @Independent(absent = true) @NotModified
        MutableInterval toMutableInterval() { return null; }

        //override from org.joda.time.ReadableInterval
        @Independent @NotModified
        Period toPeriod() { return null; }

        //override from org.joda.time.ReadableInterval
        @Independent @NotModified
        Period toPeriod(@Independent @NotModified PeriodType arg0) { return null; }

        //override from java.lang.Object, org.joda.time.ReadableInterval
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class AbstractPartial implements ReadablePartial, Comparable<ReadablePartial>
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractPartial$ {
        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePartial
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }

        //override from org.joda.time.ReadablePartial
        @Independent @NotModified
        DateTimeField getField(int arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeFieldType getFieldType(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFieldType[] getFieldTypes() { return null; }
        @Independent @NotModified DateTimeField[] getFields() { return null; }
        @Independent @NotModified int[] getValues() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @NotModified
        public int hashCode() { return 0; }
        @NotModified int indexOf(@Independent @NotModified DateTimeFieldType arg0) { return 0; }
        @NotModified boolean isAfter(@Independent @NotModified ReadablePartial arg0) { return false; }
        @NotModified boolean isBefore(@Independent @NotModified ReadablePartial arg0) { return false; }
        @NotModified boolean isEqual(@Independent @NotModified ReadablePartial arg0) { return false; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }

        //override from org.joda.time.ReadablePartial
        @Independent @NotModified
        DateTime toDateTime(@Independent @NotModified ReadableInstant arg0) { return null; }

        @UnmodifiableView @NotModified
        String toString(@Independent @NotModified DateTimeFormatter arg0) { return null; }
    }

    //public abstract class AbstractPeriod implements ReadablePeriod
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractPeriod$ {
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        int get(@Independent @NotModified DurationFieldType arg0) { return 0; }

        //override from org.joda.time.ReadablePeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType(int arg0) { return null; }
        @Independent @NotModified DurationFieldType[] getFieldTypes() { return null; }
        @Independent @NotModified int[] getValues() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @NotModified
        public int hashCode() { return 0; }
        @NotModified int indexOf(@Independent @NotModified DurationFieldType arg0) { return 0; }
        //override from org.joda.time.ReadablePeriod
        @NotModified
        boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        int size() { return 0; }

        //override from org.joda.time.ReadablePeriod
        @Independent @NotModified
        MutablePeriod toMutablePeriod() { return null; }

        //override from org.joda.time.ReadablePeriod
        @Independent @NotModified
        Period toPeriod() { return null; }

        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String toString(@Independent @NotModified PeriodFormatter arg0) { return null; }
    }

    //public abstract class BaseDateTime extends AbstractDateTime implements ReadableDateTime, Serializable
    @Independent(absent = true)
    class BaseDateTime$ {
        BaseDateTime$() { }
        BaseDateTime$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        BaseDateTime$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        BaseDateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }
        BaseDateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent(absent = true) @NotModified Chronology arg7) { }

        BaseDateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent @NotModified DateTimeZone arg7) { }
        BaseDateTime$(long arg0) { }
        BaseDateTime$(long arg0, @Independent(absent = true) @NotModified Chronology arg1) { }
        BaseDateTime$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        BaseDateTime$(@Independent(absent = true) @NotModified Chronology arg0) { }
        BaseDateTime$(@Independent @NotModified DateTimeZone arg0) { }
        //override from org.joda.time.ReadableInstant
        @Independent(absent = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }

        //override from org.joda.time.ReadableInstant
        @NotModified @GetSet("iMillis")
        long getMillis() { return 0L; }
    }

    //public abstract class BaseDuration extends AbstractDuration implements ReadableDuration, Serializable
    @Container
    @Independent
    class BaseDuration$ {
        //override from org.joda.time.ReadableDuration
        @NotModified @GetSet("iMillis")
        long getMillis() { return 0L; }

        @Independent @NotModified
        Interval toIntervalFrom(@Independent @NotModified ReadableInstant arg0) { return null; }

        @Independent @NotModified
        Interval toIntervalTo(@Independent @NotModified ReadableInstant arg0) { return null; }
        @Independent @NotModified Period toPeriod(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified Period toPeriod(@Independent @NotModified PeriodType arg0) { return null; }
        @Independent @NotModified
        Period toPeriod(@Independent @NotModified PeriodType arg0, @Independent @NotModified Chronology arg1) {
            return null;
        }
        @Independent @NotModified Period toPeriodFrom(@Independent @NotModified ReadableInstant arg0) { return null; }
        @Independent @NotModified
        Period toPeriodFrom(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified PeriodType arg1) {
            return null;
        }
        @Independent @NotModified Period toPeriodTo(@Independent @NotModified ReadableInstant arg0) { return null; }
        @Independent @NotModified
        Period toPeriodTo(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified PeriodType arg1) {
            return null;
        }
    }

    //public abstract class BaseInterval extends AbstractInterval implements ReadableInterval, Serializable
    @Independent(absent = true)
    class BaseInterval$ {
        //override from org.joda.time.ReadableInterval
        @Independent(absent = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }

        //override from org.joda.time.ReadableInterval
        @NotModified @GetSet("iEndMillis")
        long getEndMillis() { return 0L; }

        //override from org.joda.time.ReadableInterval
        @NotModified @GetSet("iStartMillis")
        long getStartMillis() { return 0L; }
    }

    //public abstract class BaseLocal extends AbstractPartial
    @FinalFields
    @Container
    @Independent(absent = true)
    class BaseLocal$ { }

    //public abstract class BasePartial extends AbstractPartial implements ReadablePartial, Serializable
    @FinalFields
    @Independent(absent = true)
    class BasePartial$ {
        //override from org.joda.time.ReadablePartial
        @Independent(absent = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified @GetSet("iValues")
        int getValue(int arg0) { return 0; }

        //override from org.joda.time.base.AbstractPartial
        @Independent @NotModified
        int[] getValues() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
    }

    //public abstract class BasePeriod extends AbstractPeriod implements ReadablePeriod, Serializable
    @Independent(absent = true)
    class BasePeriod$ {
        //override from org.joda.time.ReadablePeriod
        @Independent(absent = true) @NotModified @GetSet("iType")
        PeriodType getPeriodType() { return null; }

        //override from org.joda.time.ReadablePeriod
        @NotModified @GetSet("iValues")
        int getValue(int arg0) { return 0; }

        @Independent @NotModified
        Duration toDurationFrom(@Independent @NotModified ReadableInstant arg0) { return null; }

        @Independent @NotModified
        Duration toDurationTo(@Independent @NotModified ReadableInstant arg0) { return null; }
    }

    //public abstract class BaseSingleFieldPeriod implements ReadablePeriod, Comparable<BaseSingleFieldPeriod>, Serializable
    @Independent
    class BaseSingleFieldPeriod$ {
        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified BaseSingleFieldPeriod arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        int get(@Independent @NotModified DurationFieldType arg0) { return 0; }
        @UnmodifiableView @Independent @NotModified DurationFieldType getFieldType() { return null; }
        //override from org.joda.time.ReadablePeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.ReadablePeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        int getValue(int arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }

        //override from org.joda.time.ReadablePeriod
        @NotModified
        int size() { return 0; }

        //override from org.joda.time.ReadablePeriod
        @Independent @NotModified
        MutablePeriod toMutablePeriod() { return null; }

        //override from org.joda.time.ReadablePeriod
        @Independent @NotModified
        Period toPeriod() { return null; }
    }
}
