package io.codelaser.maddi.aapi.archive.libs.jodatime;
import java.math.RoundingMode;
import java.text.DateFormatSymbols;
import java.util.*;
import org.joda.time.*;
import org.joda.time.format.DateTimeFormatter;
import org.joda.time.format.PeriodFormatter;
import org.joda.time.tz.NameProvider;
import org.joda.time.tz.Provider;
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
public class OrgJodaTime {
    public static final String PACKAGE_NAME = "org.joda.time";
    //public abstract class Chronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Chronology$ {
        Chronology$() { }
        @NotModified long add(long arg0, long arg1, int arg2) { return 0L; }
        @NotModified long add(@Independent @NotModified ReadablePeriod arg0, long arg1, int arg2) { return 0L; }
        @Independent(hc = true) @NotModified DurationField centuries() { return null; }
        @Independent(hc = true) @NotModified DateTimeField centuryOfEra() { return null; }
        @Independent(hc = true) @NotModified DateTimeField clockhourOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTimeField clockhourOfHalfday() { return null; }
        @Independent(hc = true) @NotModified DateTimeField dayOfMonth() { return null; }
        @Independent(hc = true) @NotModified DateTimeField dayOfWeek() { return null; }
        @Independent(hc = true) @NotModified DateTimeField dayOfYear() { return null; }
        @Independent(hc = true) @NotModified DurationField days() { return null; }
        @Independent(hc = true) @NotModified DateTimeField era() { return null; }
        @Independent(hc = true) @NotModified DurationField eras() { return null; }
        @Independent @NotModified int[] get(@Independent @NotModified ReadablePartial arg0, long arg1) { return null; }
        @Independent @NotModified int[] get(@Independent @NotModified ReadablePeriod arg0, long arg1) { return null; }
        @Independent @NotModified
        int[] get(@Independent @NotModified ReadablePeriod arg0, long arg1, long arg2) { return null; }
        @NotModified long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }
        @NotModified long getDateTimeMillis(long arg0, int arg1, int arg2, int arg3, int arg4) { return 0L; }
        @Independent(hc = true) @NotModified DateTimeZone getZone() { return null; }
        @Independent(hc = true) @NotModified DateTimeField halfdayOfDay() { return null; }
        @Independent(hc = true) @NotModified DurationField halfdays() { return null; }
        @Independent(hc = true) @NotModified DateTimeField hourOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTimeField hourOfHalfday() { return null; }
        @Independent(hc = true) @NotModified DurationField hours() { return null; }
        @Independent(hc = true) @NotModified DurationField millis() { return null; }
        @Independent(hc = true) @NotModified DateTimeField millisOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTimeField millisOfSecond() { return null; }
        @Independent(hc = true) @NotModified DateTimeField minuteOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTimeField minuteOfHour() { return null; }
        @Independent(hc = true) @NotModified DurationField minutes() { return null; }
        @Independent(hc = true) @NotModified DateTimeField monthOfYear() { return null; }
        @Independent(hc = true) @NotModified DurationField months() { return null; }
        @Independent(hc = true) @NotModified DateTimeField secondOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTimeField secondOfMinute() { return null; }
        @Independent(hc = true) @NotModified DurationField seconds() { return null; }
        @NotModified long set(@Independent @NotModified ReadablePartial arg0, long arg1) { return 0L; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }

        @NotModified
        void validate(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified int[] arg1) { }
        @Independent(hc = true) @NotModified DateTimeField weekOfWeekyear() { return null; }
        @Independent(hc = true) @NotModified DurationField weeks() { return null; }
        @Independent(hc = true) @NotModified DateTimeField weekyear() { return null; }
        @Independent(hc = true) @NotModified DateTimeField weekyearOfCentury() { return null; }
        @Independent(hc = true) @NotModified DurationField weekyears() { return null; }
        @Independent(hc = true) @NotModified Chronology withUTC() { return null; }
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent(hc = true) @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeField year() { return null; }
        @Independent(hc = true) @NotModified DateTimeField yearOfCentury() { return null; }
        @Independent(hc = true) @NotModified DateTimeField yearOfEra() { return null; }
        @Independent(hc = true) @NotModified DurationField years() { return null; }
    }

    //public final class DateMidnight extends BaseDateTime implements ReadableDateTime, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DateMidnight$ {
        //public static final class Property extends AbstractReadableInstantFieldProperty
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified DateMidnight addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified DateMidnight addToCopy(long arg0) { return null; }
            @Independent(hc = true) @NotModified DateMidnight addWrapFieldToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified @GetSet("iInstant") DateMidnight getDateMidnight() { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(hc = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified DateMidnight roundCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified DateMidnight roundFloorCopy() { return null; }
            @Independent(hc = true) @NotModified DateMidnight roundHalfCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified DateMidnight roundHalfEvenCopy() { return null; }
            @Independent(hc = true) @NotModified DateMidnight roundHalfFloorCopy() { return null; }
            @Independent(hc = true) @NotModified DateMidnight setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            DateMidnight setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified DateMidnight setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified DateMidnight withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified DateMidnight withMinimumValue() { return null; }
        }
        DateMidnight$() { }
        DateMidnight$(@Independent @NotModified Object arg0) { }
        DateMidnight$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        DateMidnight$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        DateMidnight$(int arg0, int arg1, int arg2) { }
        DateMidnight$(int arg0, int arg1, int arg2, @Independent(hc = true) @NotModified Chronology arg3) { }
        DateMidnight$(int arg0, int arg1, int arg2, @Independent @NotModified DateTimeZone arg3) { }
        DateMidnight$(long arg0) { }
        DateMidnight$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        DateMidnight$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        DateMidnight$(@Independent(hc = true) @NotModified Chronology arg0) { }
        DateMidnight$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent(hc = true) @NotModified DateMidnight.Property centuryOfEra() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property dayOfMonth() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property dayOfWeek() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property dayOfYear() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property era() { return null; }
        @Independent(hc = true) @NotModified DateMidnight minus(long arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight minus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateMidnight minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight minusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight minusYears(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property monthOfYear() { return null; }
        @Independent @NotModified static DateMidnight now() { return null; }
        @Independent @NotModified static DateMidnight now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static DateMidnight now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static DateMidnight parse(String arg0) { return null; }
        @Independent @NotModified
        static DateMidnight parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }
        @Independent(hc = true) @NotModified DateMidnight plus(long arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight plus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateMidnight plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight plusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight plusYears(int arg0) { return null; }
        @Independent @NotModified
        DateMidnight.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent(hc = true) @NotModified Interval toInterval() { return null; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate() { return null; }
        @Independent(hc = true) @NotModified YearMonthDay toYearMonthDay() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property weekOfWeekyear() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property weekyear() { return null; }
        @Independent(hc = true) @NotModified DateMidnight withCenturyOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight withChronology(@Independent @NotModified Chronology arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withDayOfWeek(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withDayOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withDurationAdded(long arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight withDurationAdded(@Independent @NotModified ReadableDuration arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        DateMidnight withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        DateMidnight withFields(@Independent @NotModified ReadablePartial arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withMillis(long arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withWeekOfWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withYearOfCentury(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight withYearOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight withZoneRetainFields(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property year() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property yearOfCentury() { return null; }
        @Independent(hc = true) @NotModified DateMidnight.Property yearOfEra() { return null; }
    }

    //public final class DateTime extends BaseDateTime implements ReadableDateTime, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DateTime$ {
        //public static final class Property extends AbstractReadableInstantFieldProperty
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified DateTime addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified DateTime addToCopy(long arg0) { return null; }
            @Independent(hc = true) @NotModified DateTime addWrapFieldToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified @GetSet("iInstant") DateTime getDateTime() { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(hc = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified DateTime roundCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified DateTime roundFloorCopy() { return null; }
            @Independent(hc = true) @NotModified DateTime roundHalfCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified DateTime roundHalfEvenCopy() { return null; }
            @Independent(hc = true) @NotModified DateTime roundHalfFloorCopy() { return null; }
            @Independent(hc = true) @NotModified DateTime setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            DateTime setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified DateTime setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified DateTime withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified DateTime withMinimumValue() { return null; }
        }
        DateTime$() { }
        DateTime$(@Independent @NotModified Object arg0) { }
        DateTime$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        DateTime$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        DateTime$(int arg0, int arg1, int arg2, int arg3, int arg4) { }
        DateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5) { }
        DateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }
        DateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent(hc = true) @NotModified Chronology arg7) { }

        DateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent @NotModified DateTimeZone arg7) { }

        DateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            @Independent(hc = true) @NotModified Chronology arg6) { }

        DateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            @Independent @NotModified DateTimeZone arg6) { }

        DateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            @Independent(hc = true) @NotModified Chronology arg5) { }
        DateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, @Independent @NotModified DateTimeZone arg5) { }
        DateTime$(long arg0) { }
        DateTime$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        DateTime$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        DateTime$(@Independent(hc = true) @NotModified Chronology arg0) { }
        DateTime$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent(hc = true) @NotModified DateTime.Property centuryOfEra() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property dayOfMonth() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property dayOfWeek() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property dayOfYear() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property era() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property hourOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property millisOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property millisOfSecond() { return null; }
        @Independent(hc = true) @NotModified DateTime minus(long arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime minus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime minusYears(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime.Property minuteOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property minuteOfHour() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property monthOfYear() { return null; }
        @Independent @NotModified static DateTime now() { return null; }
        @Independent @NotModified static DateTime now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static DateTime now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static DateTime parse(String arg0) { return null; }
        @Independent @NotModified
        static DateTime parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }
        @Independent(hc = true) @NotModified DateTime plus(long arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime plus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime plusYears(int arg0) { return null; }
        @Independent @NotModified
        DateTime.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime.Property secondOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property secondOfMinute() { return null; }
        @Independent(hc = true) @NotModified DateMidnight toDateMidnight() { return null; }
        //override from org.joda.time.ReadableDateTime, org.joda.time.base.AbstractInstant
        @Fluent @Independent @NotModified
        DateTime toDateTime() { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified Chronology arg0) { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent @NotModified
        DateTime toDateTime(@Independent @NotModified DateTimeZone arg0) { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent(hc = true) @NotModified
        DateTime toDateTimeISO() { return null; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime toLocalDateTime() { return null; }
        @Independent(hc = true) @NotModified LocalTime toLocalTime() { return null; }
        @Independent(hc = true) @NotModified TimeOfDay toTimeOfDay() { return null; }
        @Independent(hc = true) @NotModified YearMonthDay toYearMonthDay() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property weekOfWeekyear() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property weekyear() { return null; }
        @Independent(hc = true) @NotModified DateTime withCenturyOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withChronology(@Independent @NotModified Chronology arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withDate(int arg0, int arg1, int arg2) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withDate(@Independent @NotModified LocalDate arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withDayOfWeek(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withDayOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withDurationAdded(long arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withDurationAdded(@Independent @NotModified ReadableDuration arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified DateTime withEarlierOffsetAtOverlap() { return null; }
        @Independent(hc = true) @NotModified DateTime withEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        DateTime withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        DateTime withFields(@Independent @NotModified ReadablePartial arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withHourOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withLaterOffsetAtOverlap() { return null; }
        @Independent(hc = true) @NotModified DateTime withMillis(long arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withMillisOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withMillisOfSecond(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withMinuteOfHour(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified DateTime withSecondOfMinute(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withTime(int arg0, int arg1, int arg2, int arg3) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withTime(@Independent @NotModified LocalTime arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withTimeAtStartOfDay() { return null; }
        @Independent(hc = true) @NotModified DateTime withWeekOfWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withYearOfCentury(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime withYearOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTime withZone(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime withZoneRetainFields(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime.Property year() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property yearOfCentury() { return null; }
        @Independent(hc = true) @NotModified DateTime.Property yearOfEra() { return null; }
    }

    //public class DateTimeComparator implements Comparator<Object>, Serializable
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DateTimeComparator$ {
        //override from java.util.Comparator
        @NotModified
        int compare(@Independent @NotModified Object arg0, @Independent @NotModified Object arg1) { return 0; }

        //override from java.lang.Object, java.util.Comparator
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeComparator getDateOnlyInstance() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeComparator getInstance() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeComparator getInstance(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeComparator getInstance(
            @Independent @NotModified DateTimeFieldType arg0,
            @Independent @NotModified DateTimeFieldType arg1) { return null; }
        @Independent(hc = true) @NotModified @GetSet("iLowerLimit") DateTimeFieldType getLowerLimit() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeComparator getTimeOnlyInstance() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iUpperLimit") DateTimeFieldType getUpperLimit() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class DateTimeConstants
    @ImmutableContainer(hc = true)
    @Independent
    class DateTimeConstants$ {
        static final int AD = 0;
        static final int AM = 0;
        static final int APRIL = 0;
        static final int AUGUST = 0;
        static final int BC = 0;
        static final int BCE = 0;
        static final int CE = 0;
        static final int DAYS_PER_WEEK = 0;
        static final int DECEMBER = 0;
        static final int FEBRUARY = 0;
        static final int FRIDAY = 0;
        static final int HOURS_PER_DAY = 0;
        static final int HOURS_PER_WEEK = 0;
        static final int JANUARY = 0;
        static final int JULY = 0;
        static final int JUNE = 0;
        static final int MARCH = 0;
        static final int MAY = 0;
        static final int MILLIS_PER_DAY = 0;
        static final int MILLIS_PER_HOUR = 0;
        static final int MILLIS_PER_MINUTE = 0;
        static final int MILLIS_PER_SECOND = 0;
        static final int MILLIS_PER_WEEK = 0;
        static final int MINUTES_PER_DAY = 0;
        static final int MINUTES_PER_HOUR = 0;
        static final int MINUTES_PER_WEEK = 0;
        static final int MONDAY = 0;
        static final int NOVEMBER = 0;
        static final int OCTOBER = 0;
        static final int PM = 0;
        static final int SATURDAY = 0;
        static final int SECONDS_PER_DAY = 0;
        static final int SECONDS_PER_HOUR = 0;
        static final int SECONDS_PER_MINUTE = 0;
        static final int SECONDS_PER_WEEK = 0;
        static final int SEPTEMBER = 0;
        static final int SUNDAY = 0;
        static final int THURSDAY = 0;
        static final int TUESDAY = 0;
        static final int WEDNESDAY = 0;
    }

    //public abstract class DateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DateTimeField$ {
        DateTimeField$() { }
        @NotModified long add(long arg0, int arg1) { return 0L; }
        @NotModified long add(long arg0, long arg1) { return 0L; }
        @Independent @NotModified
        int[] add(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }
        @NotModified long addWrapField(long arg0, int arg1) { return 0L; }
        @Independent(hc = true) @NotModified
        int[] addWrapField(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        @Independent @NotModified
        int[] addWrapPartial(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }
        @NotModified int get(long arg0) { return 0; }
        @NotModified String getAsShortText(int arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified String getAsShortText(long arg0) { return null; }
        @NotModified String getAsShortText(long arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified
        String getAsShortText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        @NotModified
        String getAsShortText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }
        @NotModified String getAsText(int arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified String getAsText(long arg0) { return null; }
        @NotModified String getAsText(long arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified
        String getAsText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        @NotModified
        String getAsText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }
        @NotModified int getDifference(long arg0, long arg1) { return 0; }
        @NotModified long getDifferenceAsLong(long arg0, long arg1) { return 0L; }
        @Independent(hc = true) @NotModified DurationField getDurationField() { return null; }
        @NotModified int getLeapAmount(long arg0) { return 0; }
        @Independent(hc = true) @NotModified DurationField getLeapDurationField() { return null; }
        @NotModified int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumValue() { return 0; }
        @NotModified int getMaximumValue(long arg0) { return 0; }
        @NotModified int getMaximumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }
        @NotModified
        int getMaximumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }
        @NotModified int getMinimumValue() { return 0; }
        @NotModified int getMinimumValue(long arg0) { return 0; }
        @NotModified int getMinimumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }
        @NotModified
        int getMinimumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }
        @UnmodifiableView @NotModified String getName() { return null; }
        @Independent(hc = true) @NotModified DurationField getRangeDurationField() { return null; }
        @Independent(hc = true) @NotModified DateTimeFieldType getType() { return null; }
        @NotModified boolean isLeap(long arg0) { return false; }
        @NotModified boolean isLenient() { return false; }
        @NotModified boolean isSupported() { return false; }
        @NotModified long remainder(long arg0) { return 0L; }
        @NotModified long roundCeiling(long arg0) { return 0L; }
        @NotModified long roundFloor(long arg0) { return 0L; }
        @NotModified long roundHalfCeiling(long arg0) { return 0L; }
        @NotModified long roundHalfEven(long arg0) { return 0L; }
        @NotModified long roundHalfFloor(long arg0) { return 0L; }
        @NotModified long set(long arg0, String arg1) { return 0L; }
        @NotModified long set(long arg0, String arg1, @Independent @NotModified Locale arg2) { return 0L; }
        @NotModified long set(long arg0, int arg1) { return 0L; }
        @Independent @NotModified
        int[] set(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            String arg3,
            @Independent @NotModified Locale arg4) { return null; }

        @Independent @NotModified
        int[] set(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }
        @NotModified long setExtended(long arg0, int arg1) { return 0L; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public abstract class DateTimeFieldType implements Serializable
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DateTimeFieldType$ {
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType centuryOfEra() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType clockhourOfDay() { return null; }

        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType clockhourOfHalfday() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType dayOfMonth() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType dayOfWeek() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType dayOfYear() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType era() { return null; }
        @Independent(hc = true) @NotModified DurationFieldType getDurationType() { return null; }
        @Independent @NotModified DateTimeField getField(@Independent @NotModified Chronology arg0) { return null; }
        @NotModified @GetSet("iName") String getName() { return null; }
        @Independent(hc = true) @NotModified DurationFieldType getRangeDurationType() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType halfdayOfDay() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType hourOfDay() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType hourOfHalfday() { return null; }
        @NotModified boolean isSupported(@Independent @NotModified Chronology arg0) { return false; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType millisOfDay() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType millisOfSecond() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType minuteOfDay() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType minuteOfHour() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType monthOfYear() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType secondOfDay() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType secondOfMinute() { return null; }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType weekOfWeekyear() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType weekyear() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType weekyearOfCentury() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType year() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified
        static DateTimeFieldType yearOfCentury() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DateTimeFieldType yearOfEra() { return null; }
    }

    //public class DateTimeUtils
    @Container
    @Independent(absent = true)
    class DateTimeUtils$ {
        @Immutable(hc = true)
        @Independent(hc = true)
        @NotModified
        static final DateTimeUtils.MillisProvider SYSTEM_MILLIS_PROVIDER = null;

        //public interface MillisProvider
        @ImmutableContainer(hc = true)
        @Independent
        class MillisProvider { @NotModified long getMillis() { return 0L; } }
        @NotModified static long currentTimeMillis() { return 0L; }
        @NotModified static long fromJulianDay(double arg0) { return 0L; }
        @Independent @NotModified
        static Chronology getChronology(@Independent @NotModified Chronology arg0) { return null; }

        @Independent @NotModified
        static DateFormatSymbols getDateFormatSymbols(@Independent @NotModified Locale arg0) { return null; }

        @Independent(absent = true) @NotModified
        static Map<String, DateTimeZone> getDefaultTimeZoneNames() { return null; }
        @NotModified static long getDurationMillis(@Independent @NotModified ReadableDuration arg0) { return 0L; }
        @Independent @NotModified
        static Chronology getInstantChronology(@Independent @NotModified ReadableInstant arg0) { return null; }
        @NotModified static long getInstantMillis(@Independent @NotModified ReadableInstant arg0) { return 0L; }
        @Independent @NotModified
        static Chronology getIntervalChronology(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent @NotModified
        static Chronology getIntervalChronology(@Independent @NotModified ReadableInterval arg0) { return null; }

        @Independent @NotModified
        static PeriodType getPeriodType(@Independent @NotModified PeriodType arg0) { return null; }

        @UnmodifiableView @Independent @NotModified
        static ReadableInterval getReadableInterval(@Independent(dependentReturnValue = true) @NotModified ReadableInterval arg0) { return null; }

        @Independent @NotModified
        static DateTimeZone getZone(@Independent @NotModified DateTimeZone arg0) { return null; }
        @NotModified static boolean isContiguous(@Independent @NotModified ReadablePartial arg0) { return false; }
        @StaticSideEffects @Modified static void setCurrentMillisFixed(long arg0) { }
        @StaticSideEffects @Modified static void setCurrentMillisOffset(long arg0) { }
        @StaticSideEffects @Modified
        static void setCurrentMillisProvider(@Independent(hc = true) @NotModified DateTimeUtils.MillisProvider arg0) { }
        @StaticSideEffects @Modified static void setCurrentMillisSystem() { }
        @StaticSideEffects @Modified
        static void setDefaultTimeZoneNames(@Independent(absent = true) @NotModified Map<String, DateTimeZone> arg0) { }
        @NotModified static double toJulianDay(long arg0) { return 0.0; }
        @NotModified static long toJulianDayNumber(long arg0) { return 0L; }
    }

    //public abstract class DateTimeZone implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DateTimeZone$ {
        static final String DEFAULT_TZ_DATA_PATH = null;
        @Independent(absent = true) static final DateTimeZone UTC = null;
        @NotModified long adjustOffset(long arg0, boolean arg1) { return 0L; }
        @NotModified long convertLocalToUTC(long arg0, boolean arg1) { return 0L; }
        @NotModified long convertLocalToUTC(long arg0, boolean arg1, long arg2) { return 0L; }
        @NotModified long convertUTCToLocal(long arg0) { return 0L; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @Independent(hc = true) @NotModified static DateTimeZone forID(String arg0) { return null; }
        @Independent(hc = true) @NotModified static DateTimeZone forOffsetHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static DateTimeZone forOffsetHoursMinutes(int arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified static DateTimeZone forOffsetMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static DateTimeZone forTimeZone(@Independent @NotModified TimeZone arg0) { return null; }
        @Independent @NotModified static Set<String> getAvailableIDs() { return null; }
        @Independent(hc = true) @NotModified static DateTimeZone getDefault() { return null; }
        @NotModified @GetSet("iID") String getID() { return null; }
        @NotModified
        long getMillisKeepLocal(@Independent(hc = true) @NotModified DateTimeZone arg0, long arg1) { return 0L; }
        @UnmodifiableView @NotModified String getName(long arg0) { return null; }
        @UnmodifiableView @NotModified
        String getName(long arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified String getNameKey(long arg0) { return null; }
        @Independent(hc = true) @NotModified static NameProvider getNameProvider() { return null; }
        @NotModified int getOffset(long arg0) { return 0; }
        @NotModified int getOffset(@Independent @NotModified ReadableInstant arg0) { return 0; }
        @NotModified int getOffsetFromLocal(long arg0) { return 0; }
        @Independent(hc = true) @NotModified static Provider getProvider() { return null; }
        @UnmodifiableView @NotModified String getShortName(long arg0) { return null; }
        @UnmodifiableView @NotModified
        String getShortName(long arg0, @Independent @NotModified Locale arg1) { return null; }
        @NotModified int getStandardOffset(long arg0) { return 0; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isFixed() { return false; }
        @NotModified boolean isLocalDateTimeGap(@Independent @NotModified LocalDateTime arg0) { return false; }
        @NotModified boolean isStandardOffset(long arg0) { return false; }
        @NotModified long nextTransition(long arg0) { return 0L; }
        @NotModified long previousTransition(long arg0) { return 0L; }
        @StaticSideEffects @Modified static void setDefault(@Independent @NotModified DateTimeZone arg0) { }
        @StaticSideEffects @Modified static void setNameProvider(@Independent @NotModified NameProvider arg0) { }
        @StaticSideEffects @Modified static void setProvider(@Independent @NotModified Provider arg0) { }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @Independent @NotModified TimeZone toTimeZone() { return null; }
    }

    //public final class Days extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Days$ {
        @Independent @NotModified static final Days FIVE = null;
        @Independent @NotModified static final Days FOUR = null;
        @Independent @NotModified static final Days MAX_VALUE = null;
        @Independent @NotModified static final Days MIN_VALUE = null;
        @Independent @NotModified static final Days ONE = null;
        @Independent @NotModified static final Days SEVEN = null;
        @Independent @NotModified static final Days SIX = null;
        @Independent @NotModified static final Days THREE = null;
        @Independent @NotModified static final Days TWO = null;
        @Independent(absent = true) @NotModified static final Days ZERO = null;
        @Independent(hc = true) @NotModified static Days days(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Days daysBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Days daysBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Days daysIn(@Independent @NotModified ReadableInterval arg0) { return null; }
        @Independent(hc = true) @NotModified Days dividedBy(int arg0) { return null; }
        @NotModified int getDays() { return 0; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }

        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Days arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Days arg0) { return false; }
        @Independent(hc = true) @NotModified Days minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Days minus(@Independent @NotModified Days arg0) { return null; }
        @Independent(hc = true) @NotModified Days multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Days negated() { return null; }
        @Independent(hc = true) @NotModified static Days parseDays(String arg0) { return null; }
        @Independent(hc = true) @NotModified Days plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Days plus(@Independent @NotModified Days arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Days standardDaysIn(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        @Independent @NotModified Weeks toStandardWeeks() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public final class Duration extends BaseDuration implements ReadableDuration, Serializable
    //annotated as EXPECTED; computed mutable @Dependent @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Duration$ {
        @Independent(absent = true) @NotModified static final Duration ZERO = null;
        Duration$(@Independent @NotModified Object arg0) { }
        Duration$(long arg0) { }
        Duration$(long arg0, long arg1) { }
        Duration$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableInstant arg1) { }
        @Independent @NotModified Duration abs() { return null; }
        @Independent @NotModified Duration dividedBy(long arg0) { return null; }
        @Independent @NotModified
        Duration dividedBy(long arg0, @Independent @NotModified RoundingMode arg1) { return null; }
        @NotModified long getStandardDays() { return 0L; }
        @NotModified long getStandardHours() { return 0L; }
        @NotModified long getStandardMinutes() { return 0L; }
        @NotModified long getStandardSeconds() { return 0L; }
        @Independent(hc = true) @NotModified static Duration millis(long arg0) { return null; }
        @Independent @NotModified Duration minus(long arg0) { return null; }
        @Independent @NotModified Duration minus(@Independent @NotModified ReadableDuration arg0) { return null; }
        @Independent @NotModified Duration multipliedBy(long arg0) { return null; }
        @Independent @NotModified Duration negated() { return null; }
        @Independent @NotModified static Duration parse(String arg0) { return null; }
        @Independent @NotModified Duration plus(long arg0) { return null; }
        @Independent @NotModified Duration plus(@Independent @NotModified ReadableDuration arg0) { return null; }
        @Independent(hc = true) @NotModified static Duration standardDays(long arg0) { return null; }
        @Independent(hc = true) @NotModified static Duration standardHours(long arg0) { return null; }
        @Independent(hc = true) @NotModified static Duration standardMinutes(long arg0) { return null; }
        @Independent(hc = true) @NotModified static Duration standardSeconds(long arg0) { return null; }
        //override from org.joda.time.ReadableDuration, org.joda.time.base.AbstractDuration
        @Fluent @Independent @NotModified
        Duration toDuration() { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        @Independent @NotModified Duration withDurationAdded(long arg0, int arg1) { return null; }
        @Independent @NotModified
        Duration withDurationAdded(@Independent @NotModified ReadableDuration arg0, int arg1) { return null; }
        @Independent @NotModified Duration withMillis(long arg0) { return null; }
    }

    //public abstract class DurationField implements Comparable<DurationField>
    //annotated as EXPECTED; computed @FinalFields @Independent(hc = true) @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DurationField$ {
        DurationField$() { }
        @NotModified long add(long arg0, int arg1) { return 0L; }
        @NotModified long add(long arg0, long arg1) { return 0L; }
        @NotModified int getDifference(long arg0, long arg1) { return 0; }
        @NotModified long getDifferenceAsLong(long arg0, long arg1) { return 0L; }
        @NotModified long getMillis(int arg0) { return 0L; }
        @NotModified long getMillis(int arg0, long arg1) { return 0L; }
        @NotModified long getMillis(long arg0) { return 0L; }
        @NotModified long getMillis(long arg0, long arg1) { return 0L; }
        @UnmodifiableView @NotModified String getName() { return null; }
        @Independent(hc = true) @NotModified DurationFieldType getType() { return null; }
        @NotModified long getUnitMillis() { return 0L; }
        @NotModified int getValue(long arg0) { return 0; }
        @NotModified int getValue(long arg0, long arg1) { return 0; }
        @NotModified long getValueAsLong(long arg0) { return 0L; }
        @NotModified long getValueAsLong(long arg0, long arg1) { return 0L; }
        @NotModified boolean isPrecise() { return false; }
        @NotModified boolean isSupported() { return false; }
        @NotModified long subtract(long arg0, int arg1) { return 0L; }
        @NotModified long subtract(long arg0, long arg1) { return 0L; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public abstract class DurationFieldType implements Serializable
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DurationFieldType$ {
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType centuries() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType days() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType eras() { return null; }
        @Independent @NotModified DurationField getField(@Independent @NotModified Chronology arg0) { return null; }
        @NotModified @GetSet("iName") String getName() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType halfdays() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType hours() { return null; }
        @NotModified boolean isSupported(@Independent @NotModified Chronology arg0) { return false; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType millis() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType minutes() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType months() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType seconds() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType weeks() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType weekyears() { return null; }
        @UnmodifiableView @Independent(hc = true) @NotModified static DurationFieldType years() { return null; }
    }

    //public final class Hours extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Hours$ {
        @Independent @NotModified static final Hours EIGHT = null;
        @Independent @NotModified static final Hours FIVE = null;
        @Independent @NotModified static final Hours FOUR = null;
        @Independent @NotModified static final Hours MAX_VALUE = null;
        @Independent @NotModified static final Hours MIN_VALUE = null;
        @Independent @NotModified static final Hours ONE = null;
        @Independent @NotModified static final Hours SEVEN = null;
        @Independent @NotModified static final Hours SIX = null;
        @Independent @NotModified static final Hours THREE = null;
        @Independent @NotModified static final Hours TWO = null;
        @Independent(absent = true) @NotModified static final Hours ZERO = null;
        @Independent(hc = true) @NotModified Hours dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }
        @NotModified int getHours() { return 0; }
        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @Independent(hc = true) @NotModified static Hours hours(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Hours hoursBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Hours hoursBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Hours hoursIn(@Independent @NotModified ReadableInterval arg0) { return null; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Hours arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Hours arg0) { return false; }
        @Independent(hc = true) @NotModified Hours minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Hours minus(@Independent @NotModified Hours arg0) { return null; }
        @Independent(hc = true) @NotModified Hours multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Hours negated() { return null; }
        @Independent(hc = true) @NotModified static Hours parseHours(String arg0) { return null; }
        @Independent(hc = true) @NotModified Hours plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Hours plus(@Independent @NotModified Hours arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Hours standardHoursIn(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        @Independent @NotModified Weeks toStandardWeeks() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class IllegalFieldValueException extends IllegalArgumentException
    @Container
    @Independent(absent = true)
    class IllegalFieldValueException$ {
        IllegalFieldValueException$(
            String arg0,
            @Independent(hc = true) @NotModified Number arg1,
            @Independent(hc = true) @NotModified Number arg2,
            @Independent(hc = true) @NotModified Number arg3) { }
        IllegalFieldValueException$(String arg0, String arg1) { }
        IllegalFieldValueException$(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified Number arg1,
            @Independent(hc = true) @NotModified Number arg2,
            @Independent(hc = true) @NotModified Number arg3) { }

        IllegalFieldValueException$(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified Number arg1,
            @Independent(hc = true) @NotModified Number arg2,
            @Independent(hc = true) @NotModified Number arg3,
            String arg4) { }

        IllegalFieldValueException$(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified Number arg1,
            String arg2) { }
        IllegalFieldValueException$(@Independent(hc = true) @NotModified DateTimeFieldType arg0, String arg1) { }
        IllegalFieldValueException$(
            @Independent(hc = true) @NotModified DurationFieldType arg0,
            @Independent(hc = true) @NotModified Number arg1,
            @Independent(hc = true) @NotModified Number arg2,
            @Independent(hc = true) @NotModified Number arg3) { }
        IllegalFieldValueException$(@Independent(hc = true) @NotModified DurationFieldType arg0, String arg1) { }
        @Independent(hc = true) @NotModified @GetSet("iDateTimeFieldType")
        DateTimeFieldType getDateTimeFieldType() { return null; }

        @Independent(hc = true) @NotModified @GetSet("iDurationFieldType")
        DurationFieldType getDurationFieldType() { return null; }
        @NotModified @GetSet("iFieldName") String getFieldName() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iNumberValue") Number getIllegalNumberValue() { return null; }
        @NotModified @GetSet("iStringValue") String getIllegalStringValue() { return null; }
        @UnmodifiableView @NotModified String getIllegalValueAsString() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iLowerBound") Number getLowerBound() { return null; }
        //override from java.lang.Throwable
        @NotModified @GetSet("iMessage")
        String getMessage() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iUpperBound") Number getUpperBound() { return null; }
        @Modified void prependMessage(String arg0) { }
    }

    //public class IllegalInstantException extends IllegalArgumentException
    @FinalFields
    @Container
    @Independent(absent = true)
    class IllegalInstantException$ {
        IllegalInstantException$(String arg0) { }
        IllegalInstantException$(long arg0, String arg1) { }
        @NotModified static boolean isIllegalInstant(@Independent @NotModified Throwable arg0) { return false; }
    }

    //public final class Instant extends AbstractInstant implements ReadableInstant, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Instant$ {
        @Independent @NotModified static final Instant EPOCH = null;
        Instant$() { }
        Instant$(@Independent @NotModified Object arg0) { }
        Instant$(long arg0) { }
        //override from org.joda.time.ReadableInstant
        @Independent @NotModified
        Chronology getChronology() { return null; }

        //override from org.joda.time.ReadableInstant
        @NotModified @GetSet("iMillis")
        long getMillis() { return 0L; }
        @UnmodifiableView @Independent @NotModified Instant minus(long arg0) { return null; }
        @UnmodifiableView @Independent @NotModified
        Instant minus(@Independent @NotModified ReadableDuration arg0) { return null; }
        @UnmodifiableView @Independent @NotModified static Instant now() { return null; }
        @UnmodifiableView @Independent @NotModified static Instant ofEpochMilli(long arg0) { return null; }
        @UnmodifiableView @Independent @NotModified static Instant ofEpochSecond(long arg0) { return null; }
        @UnmodifiableView @Independent @NotModified static Instant parse(String arg0) { return null; }
        @UnmodifiableView @Independent @NotModified
        static Instant parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }
        @UnmodifiableView @Independent @NotModified Instant plus(long arg0) { return null; }
        @UnmodifiableView @Independent @NotModified
        Instant plus(@Independent @NotModified ReadableDuration arg0) { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent @NotModified
        DateTime toDateTime() { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent @NotModified
        DateTime toDateTimeISO() { return null; }

        //override from org.joda.time.ReadableInstant, org.joda.time.base.AbstractInstant
        @UnmodifiableView @Fluent @Independent @NotModified
        Instant toInstant() { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent @NotModified
        MutableDateTime toMutableDateTime() { return null; }

        //override from org.joda.time.base.AbstractInstant
        @Independent @NotModified
        MutableDateTime toMutableDateTimeISO() { return null; }
        @UnmodifiableView @Independent @NotModified Instant withDurationAdded(long arg0, int arg1) { return null; }
        @UnmodifiableView @Independent @NotModified
        Instant withDurationAdded(@Independent @NotModified ReadableDuration arg0, int arg1) { return null; }
        @UnmodifiableView @Independent @NotModified Instant withMillis(long arg0) { return null; }
    }

    //public final class Interval extends BaseInterval implements ReadableInterval, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Interval$ {
        Interval$(@Independent @NotModified Object arg0) { }
        Interval$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        Interval$(long arg0, long arg1) { }
        Interval$(long arg0, long arg1, @Independent(hc = true) @NotModified Chronology arg2) { }
        Interval$(long arg0, long arg1, @Independent @NotModified DateTimeZone arg2) { }
        Interval$(
            @Independent @NotModified ReadableDuration arg0,
            @Independent(hc = true) @NotModified ReadableInstant arg1) { }

        Interval$(
            @Independent(hc = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableDuration arg1) { }

        Interval$(
            @Independent(hc = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { }
        Interval$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadablePeriod arg1) { }
        Interval$(@Independent @NotModified ReadablePeriod arg0, @Independent @NotModified ReadableInstant arg1) { }
        @NotModified boolean abuts(@Independent @NotModified ReadableInterval arg0) { return false; }
        @Independent(hc = true) @NotModified
        Interval gap(@Independent @NotModified ReadableInterval arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval overlap(@Independent @NotModified ReadableInterval arg0) { return null; }
        @Independent @NotModified static Interval parse(String arg0) { return null; }
        @Independent @NotModified static Interval parseWithOffset(String arg0) { return null; }
        //override from org.joda.time.ReadableInterval, org.joda.time.base.AbstractInterval
        @Fluent @Independent @NotModified
        Interval toInterval() { return null; }

        @Independent(hc = true) @NotModified
        Interval withChronology(@Independent @NotModified Chronology arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval withDurationAfterStart(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval withDurationBeforeEnd(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval withEnd(@Independent @NotModified ReadableInstant arg0) { return null; }
        @Independent(hc = true) @NotModified Interval withEndMillis(long arg0) { return null; }
        @Independent(hc = true) @NotModified
        Interval withPeriodAfterStart(@Independent @NotModified ReadablePeriod arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval withPeriodBeforeEnd(@Independent @NotModified ReadablePeriod arg0) { return null; }

        @Independent(hc = true) @NotModified
        Interval withStart(@Independent @NotModified ReadableInstant arg0) { return null; }
        @Independent(hc = true) @NotModified Interval withStartMillis(long arg0) { return null; }
    }

    //public class JodaTimePermission extends BasicPermission
    @FinalFields
    @Container
    @Independent(absent = true)
    class JodaTimePermission$ { JodaTimePermission$(String arg0) { } }

    //public final class LocalDate extends BaseLocal implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class LocalDate$ {
        //public static final class Property extends AbstractReadableInstantFieldProperty
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified LocalDate addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalDate addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(hc = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iInstant") LocalDate getLocalDate() { return null; }
            @Independent(hc = true) @NotModified LocalDate roundCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDate roundFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDate roundHalfCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDate roundHalfEvenCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDate roundHalfFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDate setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            LocalDate setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified LocalDate setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalDate withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified LocalDate withMinimumValue() { return null; }
        }
        LocalDate$() { }
        LocalDate$(@Independent @NotModified Object arg0) { }
        LocalDate$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalDate$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalDate$(int arg0, int arg1, int arg2) { }
        LocalDate$(int arg0, int arg1, int arg2, @Independent(hc = true) @NotModified Chronology arg3) { }
        LocalDate$(long arg0) { }
        LocalDate$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalDate$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalDate$(@Independent(hc = true) @NotModified Chronology arg0) { }
        LocalDate$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent(hc = true) @NotModified LocalDate.Property centuryOfEra() { return null; }
        //override from java.lang.Comparable, org.joda.time.base.AbstractPartial
        @NotModified
        int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }
        @Independent(hc = true) @NotModified LocalDate.Property dayOfMonth() { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property dayOfWeek() { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property dayOfYear() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @Independent(hc = true) @NotModified LocalDate.Property era() { return null; }
        @Independent @NotModified
        static LocalDate fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }
        @Independent @NotModified static LocalDate fromDateFields(@Independent @NotModified Date arg0) { return null; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }
        @NotModified int getCenturyOfEra() { return 0; }
        //override from org.joda.time.ReadablePartial
        @Independent(hc = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }
        @NotModified int getDayOfMonth() { return 0; }
        @NotModified int getDayOfWeek() { return 0; }
        @NotModified int getDayOfYear() { return 0; }
        @NotModified int getEra() { return 0; }
        @NotModified int getMonthOfYear() { return 0; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int getValue(int arg0) { return 0; }
        @NotModified int getWeekOfWeekyear() { return 0; }
        @NotModified int getWeekyear() { return 0; }
        @NotModified int getYear() { return 0; }
        @NotModified int getYearOfCentury() { return 0; }
        @NotModified int getYearOfEra() { return 0; }
        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @NotModified boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }
        @Independent(hc = true) @NotModified
        LocalDate minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate minusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate minusYears(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property monthOfYear() { return null; }
        @Independent @NotModified static LocalDate now() { return null; }
        @Independent @NotModified static LocalDate now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static LocalDate now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static LocalDate parse(String arg0) { return null; }
        @Independent @NotModified
        static LocalDate parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDate plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate plusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate plusYears(int arg0) { return null; }
        @Independent @NotModified
        LocalDate.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent @NotModified Date toDate() { return null; }
        @Independent(hc = true) @NotModified DateMidnight toDateMidnight() { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight toDateMidnight(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified LocalTime arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified LocalTime arg0, @Independent @NotModified DateTimeZone arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified DateTime toDateTimeAtCurrentTime() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeAtCurrentTime(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime toDateTimeAtMidnight() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeAtMidnight(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime toDateTimeAtStartOfDay() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeAtStartOfDay(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified Interval toInterval() { return null; }
        @Independent @NotModified Interval toInterval(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime toLocalDateTime(@Independent @NotModified LocalTime arg0) { return null; }

        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property weekOfWeekyear() { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property weekyear() { return null; }
        @Independent(hc = true) @NotModified LocalDate withCenturyOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withDayOfWeek(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withDayOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDate withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDate withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDate withFields(@Independent @NotModified ReadablePartial arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDate withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified LocalDate withWeekOfWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withYearOfCentury(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate withYearOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property year() { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property yearOfCentury() { return null; }
        @Independent(hc = true) @NotModified LocalDate.Property yearOfEra() { return null; }
    }

    //public final class LocalDateTime extends BaseLocal implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class LocalDateTime$ {
        //public static final class Property extends AbstractReadableInstantFieldProperty
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified LocalDateTime addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalDateTime addToCopy(long arg0) { return null; }
            @Independent(hc = true) @NotModified LocalDateTime addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(hc = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iInstant") LocalDateTime getLocalDateTime() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime roundCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime roundFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime roundHalfCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime roundHalfEvenCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime roundHalfFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            LocalDateTime setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified LocalDateTime setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalDateTime withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified LocalDateTime withMinimumValue() { return null; }
        }
        LocalDateTime$() { }
        LocalDateTime$(@Independent @NotModified Object arg0) { }
        LocalDateTime$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalDateTime$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalDateTime$(int arg0, int arg1, int arg2, int arg3, int arg4) { }
        LocalDateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5) { }
        LocalDateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }
        LocalDateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent(hc = true) @NotModified Chronology arg7) { }
        LocalDateTime$(long arg0) { }
        LocalDateTime$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalDateTime$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalDateTime$(@Independent(hc = true) @NotModified Chronology arg0) { }
        LocalDateTime$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent(hc = true) @NotModified LocalDateTime.Property centuryOfEra() { return null; }
        //override from java.lang.Comparable, org.joda.time.base.AbstractPartial
        @NotModified
        int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }
        @Independent(hc = true) @NotModified LocalDateTime.Property dayOfMonth() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property dayOfWeek() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property dayOfYear() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @Independent(hc = true) @NotModified LocalDateTime.Property era() { return null; }
        @Independent @NotModified
        static LocalDateTime fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }

        @Independent @NotModified
        static LocalDateTime fromDateFields(@Independent @NotModified Date arg0) { return null; }

        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }
        @NotModified int getCenturyOfEra() { return 0; }
        //override from org.joda.time.ReadablePartial
        @Independent(hc = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }
        @NotModified int getDayOfMonth() { return 0; }
        @NotModified int getDayOfWeek() { return 0; }
        @NotModified int getDayOfYear() { return 0; }
        @NotModified int getEra() { return 0; }
        @NotModified int getHourOfDay() { return 0; }
        @NotModified int getMillisOfDay() { return 0; }
        @NotModified int getMillisOfSecond() { return 0; }
        @NotModified int getMinuteOfHour() { return 0; }
        @NotModified int getMonthOfYear() { return 0; }
        @NotModified int getSecondOfMinute() { return 0; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int getValue(int arg0) { return 0; }
        @NotModified int getWeekOfWeekyear() { return 0; }
        @NotModified int getWeekyear() { return 0; }
        @NotModified int getYear() { return 0; }
        @NotModified int getYearOfCentury() { return 0; }
        @NotModified int getYearOfEra() { return 0; }
        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public int hashCode() { return 0; }
        @Independent(hc = true) @NotModified LocalDateTime.Property hourOfDay() { return null; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @NotModified boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }
        @Independent(hc = true) @NotModified LocalDateTime.Property millisOfDay() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property millisOfSecond() { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime minus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        LocalDateTime minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime minusYears(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property minuteOfHour() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property monthOfYear() { return null; }
        @Independent @NotModified static LocalDateTime now() { return null; }
        @Independent @NotModified static LocalDateTime now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified
        static LocalDateTime now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static LocalDateTime parse(String arg0) { return null; }
        @Independent @NotModified
        static LocalDateTime parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDateTime plus(@Independent @NotModified ReadableDuration arg0) { return null; }

        @Independent(hc = true) @NotModified
        LocalDateTime plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime plusYears(int arg0) { return null; }
        @Independent @NotModified
        LocalDateTime.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property secondOfMinute() { return null; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent @NotModified Date toDate() { return null; }
        @Independent @NotModified Date toDate(@Independent @NotModified TimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime toDateTime() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate() { return null; }
        @Independent(hc = true) @NotModified LocalTime toLocalTime() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property weekOfWeekyear() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property weekyear() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withCenturyOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withDate(int arg0, int arg1, int arg2) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withDayOfWeek(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withDayOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime withDurationAdded(@Independent @NotModified ReadableDuration arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDateTime withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalDateTime withFields(@Independent @NotModified ReadablePartial arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withHourOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withMillisOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withMillisOfSecond(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withMinuteOfHour(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withSecondOfMinute(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalDateTime withTime(int arg0, int arg1, int arg2, int arg3) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withWeekOfWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withWeekyear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withYearOfCentury(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime withYearOfEra(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property year() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property yearOfCentury() { return null; }
        @Independent(hc = true) @NotModified LocalDateTime.Property yearOfEra() { return null; }
    }

    //public final class LocalTime extends BaseLocal implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class LocalTime$ {
        @Independent @NotModified static final LocalTime MIDNIGHT = null;
        //public static final class Property extends AbstractReadableInstantFieldProperty
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified LocalTime addCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalTime addCopy(long arg0) { return null; }
            @Independent(hc = true) @NotModified LocalTime addNoWrapToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalTime addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(hc = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iInstant") LocalTime getLocalTime() { return null; }
            @Independent(hc = true) @NotModified LocalTime roundCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalTime roundFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalTime roundHalfCeilingCopy() { return null; }
            @Independent(hc = true) @NotModified LocalTime roundHalfEvenCopy() { return null; }
            @Independent(hc = true) @NotModified LocalTime roundHalfFloorCopy() { return null; }
            @Independent(hc = true) @NotModified LocalTime setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            LocalTime setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified LocalTime setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified LocalTime withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified LocalTime withMinimumValue() { return null; }
        }
        LocalTime$() { }
        LocalTime$(@Independent @NotModified Object arg0) { }
        LocalTime$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalTime$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalTime$(int arg0, int arg1) { }
        LocalTime$(int arg0, int arg1, int arg2) { }
        LocalTime$(int arg0, int arg1, int arg2, int arg3) { }
        LocalTime$(int arg0, int arg1, int arg2, int arg3, @Independent(hc = true) @NotModified Chronology arg4) { }
        LocalTime$(long arg0) { }
        LocalTime$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        LocalTime$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        LocalTime$(@Independent(hc = true) @NotModified Chronology arg0) { }
        LocalTime$(@Independent @NotModified DateTimeZone arg0) { }
        //override from java.lang.Comparable, org.joda.time.base.AbstractPartial
        @NotModified
        int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @Independent @NotModified
        static LocalTime fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }
        @Independent @NotModified static LocalTime fromDateFields(@Independent @NotModified Date arg0) { return null; }
        @Independent @NotModified static LocalTime fromMillisOfDay(long arg0) { return null; }
        @Independent @NotModified
        static LocalTime fromMillisOfDay(long arg0, @Independent @NotModified Chronology arg1) { return null; }

        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }

        //override from org.joda.time.ReadablePartial
        @Independent(hc = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }
        @NotModified int getHourOfDay() { return 0; }
        @NotModified int getMillisOfDay() { return 0; }
        @NotModified int getMillisOfSecond() { return 0; }
        @NotModified int getMinuteOfHour() { return 0; }
        @NotModified int getSecondOfMinute() { return 0; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int getValue(int arg0) { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        public int hashCode() { return 0; }
        @Independent(hc = true) @NotModified LocalTime.Property hourOfDay() { return null; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @NotModified
        boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @NotModified boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }
        @Independent(hc = true) @NotModified LocalTime.Property millisOfDay() { return null; }
        @Independent(hc = true) @NotModified LocalTime.Property millisOfSecond() { return null; }
        @Independent(hc = true) @NotModified
        LocalTime minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime minusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime minusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime minusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime minusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime.Property minuteOfHour() { return null; }
        @Independent @NotModified static LocalTime now() { return null; }
        @Independent @NotModified static LocalTime now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static LocalTime now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static LocalTime parse(String arg0) { return null; }
        @Independent @NotModified
        static LocalTime parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalTime plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime plusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime plusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime plusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime plusSeconds(int arg0) { return null; }
        @Independent @NotModified
        LocalTime.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime.Property secondOfMinute() { return null; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent(hc = true) @NotModified DateTime toDateTimeToday() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeToday(@Independent @NotModified DateTimeZone arg0) { return null; }

        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalTime withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalTime withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        LocalTime withFields(@Independent @NotModified ReadablePartial arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime withHourOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime withMillisOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime withMillisOfSecond(int arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime withMinuteOfHour(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        LocalTime withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified LocalTime withSecondOfMinute(int arg0) { return null; }
    }

    //public final class Minutes extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Minutes$ {
        @Independent @NotModified static final Minutes MAX_VALUE = null;
        @Independent @NotModified static final Minutes MIN_VALUE = null;
        @Independent @NotModified static final Minutes ONE = null;
        @Independent @NotModified static final Minutes THREE = null;
        @Independent @NotModified static final Minutes TWO = null;
        @Independent(absent = true) @NotModified static final Minutes ZERO = null;
        @Independent(hc = true) @NotModified Minutes dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }
        @NotModified int getMinutes() { return 0; }
        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Minutes arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Minutes arg0) { return false; }
        @Independent(hc = true) @NotModified Minutes minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Minutes minus(@Independent @NotModified Minutes arg0) { return null; }
        @Independent(hc = true) @NotModified static Minutes minutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Minutes minutesBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Minutes minutesBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Minutes minutesIn(@Independent @NotModified ReadableInterval arg0) { return null; }
        @Independent(hc = true) @NotModified Minutes multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Minutes negated() { return null; }
        @Independent(hc = true) @NotModified static Minutes parseMinutes(String arg0) { return null; }
        @Independent(hc = true) @NotModified Minutes plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Minutes plus(@Independent @NotModified Minutes arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Minutes standardMinutesIn(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        @Independent @NotModified Weeks toStandardWeeks() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public final class MonthDay extends BasePartial implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class MonthDay$ {
        static final int DAY_OF_MONTH = 0;
        static final int MONTH_OF_YEAR = 0;
        //public static class Property extends AbstractPartialFieldProperty implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified MonthDay addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified MonthDay addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractPartialFieldProperty
            @NotModified
            int get() { return 0; }

            //override from org.joda.time.field.AbstractPartialFieldProperty
            @Independent @NotModified
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iBase") MonthDay getMonthDay() { return null; }
            @Independent(hc = true) @NotModified MonthDay setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            MonthDay setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified MonthDay setCopy(int arg0) { return null; }
        }
        MonthDay$() { }
        MonthDay$(@Independent @NotModified Object arg0) { }
        MonthDay$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        MonthDay$(int arg0, int arg1) { }
        MonthDay$(int arg0, int arg1, @Independent(hc = true) @NotModified Chronology arg2) { }
        MonthDay$(long arg0) { }
        MonthDay$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        MonthDay$(@Independent(hc = true) @NotModified Chronology arg0) { }
        MonthDay$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent @NotModified MonthDay.Property dayOfMonth() { return null; }
        @Independent @NotModified
        static MonthDay fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }
        @Independent @NotModified static MonthDay fromDateFields(@Independent @NotModified Date arg0) { return null; }
        @NotModified int getDayOfMonth() { return 0; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified
        DateTimeFieldType[] getFieldTypes() { return null; }
        @NotModified int getMonthOfYear() { return 0; }
        @Independent(hc = true) @NotModified
        MonthDay minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified MonthDay minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified MonthDay minusMonths(int arg0) { return null; }
        @Independent @NotModified MonthDay.Property monthOfYear() { return null; }
        @Independent @NotModified static MonthDay now() { return null; }
        @Independent @NotModified static MonthDay now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static MonthDay now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static MonthDay parse(String arg0) { return null; }
        @Independent @NotModified
        static MonthDay parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        MonthDay plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified MonthDay plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified MonthDay plusMonths(int arg0) { return null; }
        @Independent @NotModified
        MonthDay.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate(int arg0) { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.base.BasePartial
        @UnmodifiableView @NotModified
        String toString(String arg0) { return null; }

        //override from org.joda.time.base.BasePartial
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }

        @Independent(hc = true) @NotModified
        MonthDay withChronologyRetainFields(@Independent @NotModified Chronology arg0) { return null; }
        @Independent(hc = true) @NotModified MonthDay withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        MonthDay withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        MonthDay withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified MonthDay withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        MonthDay withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
    }

    //public final class Months extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Months$ {
        @Independent @NotModified static final Months EIGHT = null;
        @Independent @NotModified static final Months ELEVEN = null;
        @Independent @NotModified static final Months FIVE = null;
        @Independent @NotModified static final Months FOUR = null;
        @Independent @NotModified static final Months MAX_VALUE = null;
        @Independent @NotModified static final Months MIN_VALUE = null;
        @Independent @NotModified static final Months NINE = null;
        @Independent @NotModified static final Months ONE = null;
        @Independent @NotModified static final Months SEVEN = null;
        @Independent @NotModified static final Months SIX = null;
        @Independent @NotModified static final Months TEN = null;
        @Independent @NotModified static final Months THREE = null;
        @Independent @NotModified static final Months TWELVE = null;
        @Independent @NotModified static final Months TWO = null;
        @Independent(absent = true) @NotModified static final Months ZERO = null;
        @Independent(hc = true) @NotModified Months dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }
        @NotModified int getMonths() { return 0; }
        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Months arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Months arg0) { return false; }
        @Independent(hc = true) @NotModified Months minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Months minus(@Independent @NotModified Months arg0) { return null; }
        @Independent(hc = true) @NotModified static Months months(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Months monthsBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Months monthsBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Months monthsIn(@Independent @NotModified ReadableInterval arg0) { return null; }
        @Independent(hc = true) @NotModified Months multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Months negated() { return null; }
        @Independent(hc = true) @NotModified static Months parseMonths(String arg0) { return null; }
        @Independent(hc = true) @NotModified Months plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Months plus(@Independent @NotModified Months arg0) { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class MutableDateTime extends BaseDateTime implements ReadWritableDateTime, Cloneable, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- mutable; no method modifies an argument, only the receiver (notes-table.md)
    @Container
    @Independent(absent = true)
    class MutableDateTime$ {
        static final int ROUND_CEILING = 0;
        static final int ROUND_FLOOR = 0;
        static final int ROUND_HALF_CEILING = 0;
        static final int ROUND_HALF_EVEN = 0;
        static final int ROUND_HALF_FLOOR = 0;
        static final int ROUND_NONE = 0;
        //public static final class Property extends AbstractReadableInstantFieldProperty
        @FinalFields
        @Independent(absent = true)
        class Property {
            @Independent(absent = true) @Modified MutableDateTime add(int arg0) { return null; }
            @Independent(absent = true) @Modified MutableDateTime add(long arg0) { return null; }
            @Independent(absent = true) @Modified MutableDateTime addWrapField(int arg0) { return null; }
            //override from org.joda.time.field.AbstractReadableInstantFieldProperty
            @Independent(absent = true) @NotModified @GetSet("iField")
            DateTimeField getField() { return null; }

            @Independent(absent = true) @NotModified @GetSet("iInstant")
            MutableDateTime getMutableDateTime() { return null; }
            @Independent(absent = true) @Modified MutableDateTime roundCeiling() { return null; }
            @Independent(absent = true) @Modified MutableDateTime roundFloor() { return null; }
            @Independent(absent = true) @Modified MutableDateTime roundHalfCeiling() { return null; }
            @Independent(absent = true) @Modified MutableDateTime roundHalfEven() { return null; }
            @Independent(absent = true) @Modified MutableDateTime roundHalfFloor() { return null; }
            @Independent(absent = true) @Modified MutableDateTime set(String arg0) { return null; }
            @Independent(absent = true) @Modified
            MutableDateTime set(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(absent = true) @Modified MutableDateTime set(int arg0) { return null; }
        }
        MutableDateTime$() { }
        MutableDateTime$(@Independent @NotModified Object arg0) { }
        MutableDateTime$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        MutableDateTime$(@Independent @NotModified Object arg0, @Independent @NotModified DateTimeZone arg1) { }
        MutableDateTime$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }
        MutableDateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent(absent = true) @NotModified Chronology arg7) { }

        MutableDateTime$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            @Independent @NotModified DateTimeZone arg7) { }
        MutableDateTime$(long arg0) { }
        MutableDateTime$(long arg0, @Independent(absent = true) @NotModified Chronology arg1) { }
        MutableDateTime$(long arg0, @Independent @NotModified DateTimeZone arg1) { }
        MutableDateTime$(@Independent(absent = true) @NotModified Chronology arg0) { }
        MutableDateTime$(@Independent @NotModified DateTimeZone arg0) { }
        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(long arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(@Independent @NotModified DurationFieldType arg0, int arg1) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(@Independent @NotModified ReadableDuration arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(@Independent @NotModified ReadableDuration arg0, int arg1) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(@Independent @NotModified ReadablePeriod arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void add(@Independent @NotModified ReadablePeriod arg0, int arg1) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addDays(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addHours(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addMillis(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addMinutes(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addMonths(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addSeconds(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addWeeks(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addWeekyears(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void addYears(int arg0) { }
        @Independent(absent = true) @NotModified MutableDateTime.Property centuryOfEra() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @Independent @NotModified
        protected Object clone() { return null; }
        @UnmodifiableView @Independent @NotModified MutableDateTime copy() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property dayOfMonth() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property dayOfWeek() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property dayOfYear() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property era() { return null; }
        @Independent(absent = true) @NotModified @GetSet("iRoundingField")
        DateTimeField getRoundingField() { return null; }
        @NotModified @GetSet("iRoundingMode") int getRoundingMode() { return 0; }
        @Independent(absent = true) @NotModified MutableDateTime.Property hourOfDay() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property millisOfDay() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property millisOfSecond() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property minuteOfDay() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property minuteOfHour() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property monthOfYear() { return null; }
        @Independent @NotModified static MutableDateTime now() { return null; }
        @Independent @NotModified
        static MutableDateTime now(@Independent @NotModified Chronology arg0) { return null; }

        @Independent @NotModified
        static MutableDateTime now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static MutableDateTime parse(String arg0) { return null; }
        @Independent @NotModified
        static MutableDateTime parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent @NotModified
        MutableDateTime.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property secondOfDay() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property secondOfMinute() { return null; }
        //override from org.joda.time.ReadWritableInstant
        @Modified
        void set(@Independent @NotModified DateTimeFieldType arg0, int arg1) { }

        //override from org.joda.time.ReadWritableInstant, org.joda.time.base.BaseDateTime
        @Modified
        void setChronology(@Independent(absent = true) @NotModified Chronology arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setDate(int arg0, int arg1, int arg2) { }
        @Modified void setDate(long arg0) { }
        @Modified void setDate(@Independent @NotModified ReadableInstant arg0) { }
        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setDateTime(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setDayOfMonth(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setDayOfWeek(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setDayOfYear(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setHourOfDay(int arg0) { }

        //override from org.joda.time.ReadWritableInstant, org.joda.time.base.BaseDateTime
        @Modified
        void setMillis(long arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void setMillis(@Independent @NotModified ReadableInstant arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setMillisOfDay(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setMillisOfSecond(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setMinuteOfDay(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setMinuteOfHour(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setMonthOfYear(int arg0) { }
        @Modified void setRounding(@Independent(absent = true) @NotModified DateTimeField arg0) { }
        @Modified void setRounding(@Independent(absent = true) @NotModified DateTimeField arg0, int arg1) { }
        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setSecondOfDay(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setSecondOfMinute(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setTime(int arg0, int arg1, int arg2, int arg3) { }
        @Modified void setTime(long arg0) { }
        @Modified void setTime(@Independent @NotModified ReadableInstant arg0) { }
        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setWeekOfWeekyear(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setWeekyear(int arg0) { }

        //override from org.joda.time.ReadWritableDateTime
        @Modified
        void setYear(int arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void setZone(@Independent @NotModified DateTimeZone arg0) { }

        //override from org.joda.time.ReadWritableInstant
        @Modified
        void setZoneRetainFields(@Independent @NotModified DateTimeZone arg0) { }
        @Independent(absent = true) @NotModified MutableDateTime.Property weekOfWeekyear() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property weekyear() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property year() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property yearOfCentury() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime.Property yearOfEra() { return null; }
    }

    //public class MutableInterval extends BaseInterval implements ReadWritableInterval, Cloneable, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- mutable; no method modifies an argument, only the receiver (notes-table.md)
    @Container
    @Independent(absent = true)
    class MutableInterval$ {
        MutableInterval$() { }
        MutableInterval$(@Independent @NotModified Object arg0) { }
        MutableInterval$(
            @Independent @NotModified Object arg0,
            @Independent(absent = true) @NotModified Chronology arg1) { }
        MutableInterval$(long arg0, long arg1) { }
        MutableInterval$(long arg0, long arg1, @Independent(absent = true) @NotModified Chronology arg2) { }
        MutableInterval$(
            @Independent @NotModified ReadableDuration arg0,
            @Independent(absent = true) @NotModified ReadableInstant arg1) { }

        MutableInterval$(
            @Independent(absent = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableDuration arg1) { }

        MutableInterval$(
            @Independent(absent = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { }

        MutableInterval$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadablePeriod arg1) { }

        MutableInterval$(@Independent @NotModified ReadablePeriod arg0, @Independent @NotModified ReadableInstant arg1) { }

        //override from java.lang.Object
        @UnmodifiableView @Independent @NotModified
        protected Object clone() { return null; }
        @UnmodifiableView @Independent @NotModified MutableInterval copy() { return null; }
        @Independent @NotModified static MutableInterval parse(String arg0) { return null; }
        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setChronology(@Independent(absent = true) @NotModified Chronology arg0) { }
        @Modified void setDurationAfterStart(long arg0) { }
        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setDurationAfterStart(@Independent @NotModified ReadableDuration arg0) { }
        @Modified void setDurationBeforeEnd(long arg0) { }
        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setDurationBeforeEnd(@Independent @NotModified ReadableDuration arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setEnd(@Independent @NotModified ReadableInstant arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setEndMillis(long arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setInterval(long arg0, long arg1) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified

        void setInterval(
            @Independent(absent = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setInterval(@Independent(absent = true) @NotModified ReadableInterval arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setPeriodAfterStart(@Independent @NotModified ReadablePeriod arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setPeriodBeforeEnd(@Independent @NotModified ReadablePeriod arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setStart(@Independent @NotModified ReadableInstant arg0) { }

        //override from org.joda.time.ReadWritableInterval
        @Modified
        void setStartMillis(long arg0) { }
    }

    //public class MutablePeriod extends BasePeriod implements ReadWritablePeriod, Cloneable, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- mutable; no method modifies an argument, only the receiver (notes-table.md)
    @Container
    @Independent(absent = true)
    class MutablePeriod$ {
        MutablePeriod$() { }
        MutablePeriod$(@Independent @NotModified Object arg0) { }
        MutablePeriod$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        MutablePeriod$(@Independent @NotModified Object arg0, @Independent(absent = true) @NotModified PeriodType arg1) { }

        MutablePeriod$(
            @Independent @NotModified Object arg0,
            @Independent(absent = true) @NotModified PeriodType arg1,
            @Independent @NotModified Chronology arg2) { }
        MutablePeriod$(int arg0, int arg1, int arg2, int arg3) { }
        MutablePeriod$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        MutablePeriod$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            int arg7,
            @Independent(absent = true) @NotModified PeriodType arg8) { }
        MutablePeriod$(long arg0) { }
        MutablePeriod$(long arg0, long arg1) { }
        MutablePeriod$(long arg0, long arg1, @Independent @NotModified Chronology arg2) { }
        MutablePeriod$(long arg0, long arg1, @Independent(absent = true) @NotModified PeriodType arg2) { }
        MutablePeriod$(
            long arg0,
            long arg1,
            @Independent(absent = true) @NotModified PeriodType arg2,
            @Independent @NotModified Chronology arg3) { }
        MutablePeriod$(long arg0, @Independent @NotModified Chronology arg1) { }
        MutablePeriod$(long arg0, @Independent(absent = true) @NotModified PeriodType arg1) { }
        MutablePeriod$(
            long arg0,
            @Independent(absent = true) @NotModified PeriodType arg1,
            @Independent @NotModified Chronology arg2) { }
        MutablePeriod$(@Independent(absent = true) @NotModified PeriodType arg0) { }
        MutablePeriod$(@Independent @NotModified ReadableDuration arg0, @Independent @NotModified ReadableInstant arg1) { }

        MutablePeriod$(
            @Independent @NotModified ReadableDuration arg0,
            @Independent @NotModified ReadableInstant arg1,
            @Independent(absent = true) @NotModified PeriodType arg2) { }

        MutablePeriod$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableDuration arg1) { }

        MutablePeriod$(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableDuration arg1,
            @Independent(absent = true) @NotModified PeriodType arg2) { }

        MutablePeriod$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableInstant arg1) { }

        MutablePeriod$(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1,
            @Independent(absent = true) @NotModified PeriodType arg2) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void add(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        @Modified void add(long arg0) { }
        @Modified void add(long arg0, @Independent @NotModified Chronology arg1) { }
        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void add(@Independent @NotModified DurationFieldType arg0, int arg1) { }
        @Modified void add(@Independent @NotModified ReadableDuration arg0) { }
        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void add(@Independent @NotModified ReadableInterval arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void add(@Independent @NotModified ReadablePeriod arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addDays(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addHours(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addMillis(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addMinutes(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addMonths(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addSeconds(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addWeeks(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void addYears(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void clear() { }

        //override from java.lang.Object
        @UnmodifiableView @Independent @NotModified
        protected Object clone() { return null; }
        @UnmodifiableView @Independent @NotModified MutablePeriod copy() { return null; }
        @NotModified int getDays() { return 0; }
        @NotModified int getHours() { return 0; }
        @NotModified int getMillis() { return 0; }
        @NotModified int getMinutes() { return 0; }
        @NotModified int getMonths() { return 0; }
        @NotModified int getSeconds() { return 0; }
        @NotModified int getWeeks() { return 0; }
        @NotModified int getYears() { return 0; }
        //override from org.joda.time.base.BasePeriod
        @Modified
        void mergePeriod(@Independent @NotModified ReadablePeriod arg0) { }
        @Independent @NotModified static MutablePeriod parse(String arg0) { return null; }
        @Independent @NotModified
        static MutablePeriod parse(String arg0, @Independent @NotModified PeriodFormatter arg1) { return null; }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void set(@Independent @NotModified DurationFieldType arg0, int arg1) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setDays(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setHours(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setMillis(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setMinutes(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setMonths(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod, org.joda.time.base.BasePeriod
        @Modified
        void setPeriod(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        @Modified void setPeriod(long arg0) { }
        @Modified void setPeriod(long arg0, long arg1) { }
        @Modified void setPeriod(long arg0, long arg1, @Independent @NotModified Chronology arg2) { }
        @Modified void setPeriod(long arg0, @Independent @NotModified Chronology arg1) { }
        @Modified void setPeriod(@Independent @NotModified ReadableDuration arg0) { }
        @Modified
        void setPeriod(@Independent @NotModified ReadableDuration arg0, @Independent @NotModified Chronology arg1) { }

        @Modified
        void setPeriod(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableInstant arg1) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setPeriod(@Independent @NotModified ReadableInterval arg0) { }

        //override from org.joda.time.ReadWritablePeriod, org.joda.time.base.BasePeriod
        @Modified
        void setPeriod(@Independent @NotModified ReadablePeriod arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setSeconds(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod, org.joda.time.base.BasePeriod
        @Modified @GetSet("iValues")
        void setValue(int arg0, int arg1) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setWeeks(int arg0) { }

        //override from org.joda.time.ReadWritablePeriod
        @Modified
        void setYears(int arg0) { }
    }

    //public final class Partial extends AbstractPartial implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Partial$ {
        //public static class Property extends AbstractPartialFieldProperty implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified Partial addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified Partial addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractPartialFieldProperty
            @NotModified
            int get() { return 0; }

            //override from org.joda.time.field.AbstractPartialFieldProperty
            @Independent @NotModified
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iPartial") Partial getPartial() { return null; }
            @Independent(hc = true) @NotModified Partial setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            Partial setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified Partial setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified Partial withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified Partial withMinimumValue() { return null; }
        }
        Partial$() { }
        Partial$(@Independent(hc = true) @NotModified Chronology arg0) { }
        Partial$(@Independent @NotModified DateTimeFieldType arg0, int arg1) { }
        Partial$(
            @Independent @NotModified DateTimeFieldType arg0,
            int arg1,
            @Independent(hc = true) @NotModified Chronology arg2) { }

        Partial$(@Independent(hc = true) @NotModified DateTimeFieldType[] arg0, @Independent @NotModified int[] arg1) { }

        Partial$(
            @Independent(hc = true) @NotModified DateTimeFieldType[] arg0,
            @Independent @NotModified int[] arg1,
            @Independent(hc = true) @NotModified Chronology arg2) { }
        Partial$(@Independent(hc = true) @NotModified ReadablePartial arg0) { }
        //override from org.joda.time.ReadablePartial
        @Independent(hc = true) @NotModified @GetSet("iChronology")
        Chronology getChronology() { return null; }

        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified @GetSet("iTypes")
        DateTimeFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified
        DateTimeFieldType[] getFieldTypes() { return null; }
        @Independent(hc = true) @NotModified DateTimeFormatter getFormatter() { return null; }
        //override from org.joda.time.ReadablePartial
        @NotModified @GetSet("iValues")
        int getValue(int arg0) { return 0; }

        //override from org.joda.time.base.AbstractPartial
        @Independent @NotModified
        int[] getValues() { return null; }
        @NotModified boolean isMatch(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isMatch(@Independent @NotModified ReadablePartial arg0) { return false; }
        @Independent(hc = true) @NotModified
        Partial minus(@Independent @NotModified ReadablePeriod arg0) { return null; }

        @Independent(hc = true) @NotModified
        Partial plus(@Independent @NotModified ReadablePeriod arg0) { return null; }

        @Independent @NotModified
        Partial.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }

        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
        @UnmodifiableView @NotModified String toStringList() { return null; }
        @Independent(hc = true) @NotModified
        Partial with(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Partial withChronologyRetainFields(@Independent @NotModified Chronology arg0) { return null; }

        @Independent(hc = true) @NotModified
        Partial withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Partial withFieldAddWrapped(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Partial withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Partial withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Partial without(@Independent @NotModified DateTimeFieldType arg0) { return null; }
    }

    //public final class Period extends BasePeriod implements ReadablePeriod, Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Period$ {
        @Independent @NotModified static final Period ZERO = null;
        Period$() { }
        Period$(@Independent @NotModified Object arg0) { }
        Period$(@Independent @NotModified Object arg0, @Independent @NotModified Chronology arg1) { }
        Period$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified PeriodType arg1) { }
        Period$(
            @Independent @NotModified Object arg0,
            @Independent(hc = true) @NotModified PeriodType arg1,
            @Independent @NotModified Chronology arg2) { }
        Period$(int arg0, int arg1, int arg2, int arg3) { }
        Period$(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        Period$(
            int arg0,
            int arg1,
            int arg2,
            int arg3,
            int arg4,
            int arg5,
            int arg6,
            int arg7,
            @Independent(hc = true) @NotModified PeriodType arg8) { }
        Period$(long arg0) { }
        Period$(long arg0, long arg1) { }
        Period$(long arg0, long arg1, @Independent @NotModified Chronology arg2) { }
        Period$(long arg0, long arg1, @Independent(hc = true) @NotModified PeriodType arg2) { }
        Period$(
            long arg0,
            long arg1,
            @Independent(hc = true) @NotModified PeriodType arg2,
            @Independent @NotModified Chronology arg3) { }
        Period$(long arg0, @Independent @NotModified Chronology arg1) { }
        Period$(long arg0, @Independent(hc = true) @NotModified PeriodType arg1) { }
        Period$(
            long arg0,
            @Independent(hc = true) @NotModified PeriodType arg1,
            @Independent @NotModified Chronology arg2) { }
        Period$(@Independent @NotModified ReadableDuration arg0, @Independent @NotModified ReadableInstant arg1) { }
        Period$(
            @Independent @NotModified ReadableDuration arg0,
            @Independent @NotModified ReadableInstant arg1,
            @Independent(hc = true) @NotModified PeriodType arg2) { }
        Period$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableDuration arg1) { }
        Period$(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableDuration arg1,
            @Independent(hc = true) @NotModified PeriodType arg2) { }
        Period$(@Independent @NotModified ReadableInstant arg0, @Independent @NotModified ReadableInstant arg1) { }
        Period$(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1,
            @Independent(hc = true) @NotModified PeriodType arg2) { }
        Period$(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified ReadablePartial arg1) { }
        Period$(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1,
            @Independent(hc = true) @NotModified PeriodType arg2) { }
        @Independent @NotModified static Period days(int arg0) { return null; }
        @Independent @NotModified
        static Period fieldDifference(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }
        @NotModified int getDays() { return 0; }
        @NotModified int getHours() { return 0; }
        @NotModified int getMillis() { return 0; }
        @NotModified int getMinutes() { return 0; }
        @NotModified int getMonths() { return 0; }
        @NotModified int getSeconds() { return 0; }
        @NotModified int getWeeks() { return 0; }
        @NotModified int getYears() { return 0; }
        @Independent @NotModified static Period hours(int arg0) { return null; }
        @Independent @NotModified static Period millis(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        Period minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period minusYears(int arg0) { return null; }
        @Independent @NotModified static Period minutes(int arg0) { return null; }
        @Independent @NotModified static Period months(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period negated() { return null; }
        @Independent @NotModified Period normalizedStandard() { return null; }
        @Independent @NotModified Period normalizedStandard(@Independent @NotModified PeriodType arg0) { return null; }
        @Independent @NotModified static Period parse(String arg0) { return null; }
        @Independent @NotModified
        static Period parse(String arg0, @Independent @NotModified PeriodFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        Period plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period plusYears(int arg0) { return null; }
        @Independent @NotModified static Period seconds(int arg0) { return null; }
        //override from org.joda.time.ReadablePeriod, org.joda.time.base.AbstractPeriod
        @Fluent @Independent @NotModified
        Period toPeriod() { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        @Independent @NotModified Weeks toStandardWeeks() { return null; }
        @Independent @NotModified static Period weeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        Period withField(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Period withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        Period withFields(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified Period withHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        Period withPeriodType(@Independent @NotModified PeriodType arg0) { return null; }
        @Independent(hc = true) @NotModified Period withSeconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withWeeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified Period withYears(int arg0) { return null; }
        @Independent @NotModified static Period years(int arg0) { return null; }
    }

    //public class PeriodType implements Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class PeriodType$ {
        @Independent(hc = true) @NotModified static PeriodType dayTime() { return null; }
        @Independent(hc = true) @NotModified static PeriodType days() { return null; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @Independent(hc = true) @NotModified
        static PeriodType forFields(@Independent(hc = true) @NotModified DurationFieldType[] arg0) { return null; }

        @Independent(hc = true) @NotModified @GetSet("iTypes")
        DurationFieldType getFieldType(int arg0) { return null; }
        @NotModified @GetSet("iName") String getName() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @Independent(hc = true) @NotModified static PeriodType hours() { return null; }
        @NotModified int indexOf(@Independent @NotModified DurationFieldType arg0) { return 0; }
        @NotModified boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }
        @Independent(hc = true) @NotModified static PeriodType millis() { return null; }
        @Independent(hc = true) @NotModified static PeriodType minutes() { return null; }
        @Independent(hc = true) @NotModified static PeriodType months() { return null; }
        @Independent(hc = true) @NotModified static PeriodType seconds() { return null; }
        @NotModified int size() { return 0; }
        @Independent(hc = true) @NotModified static PeriodType standard() { return null; }
        @Independent(hc = true) @NotModified static PeriodType time() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @Independent(hc = true) @NotModified static PeriodType weeks() { return null; }
        @Independent(hc = true) @NotModified PeriodType withDaysRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withHoursRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withMillisRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withMinutesRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withMonthsRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withSecondsRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withWeeksRemoved() { return null; }
        @Independent(hc = true) @NotModified PeriodType withYearsRemoved() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearDay() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearDayTime() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearMonthDay() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearMonthDayTime() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearWeekDay() { return null; }
        @Independent(hc = true) @NotModified static PeriodType yearWeekDayTime() { return null; }
        @Independent(hc = true) @NotModified static PeriodType years() { return null; }
    }

    //public interface ReadWritableDateTime implements ReadableDateTime, ReadWritableInstant
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadWritableDateTime$ {
        @Modified void addDays(int arg0) { }
        @Modified void addHours(int arg0) { }
        @Modified void addMillis(int arg0) { }
        @Modified void addMinutes(int arg0) { }
        @Modified void addMonths(int arg0) { }
        @Modified void addSeconds(int arg0) { }
        @Modified void addWeeks(int arg0) { }
        @Modified void addWeekyears(int arg0) { }
        @Modified void addYears(int arg0) { }
        @Modified void setDate(int arg0, int arg1, int arg2) { }
        @Modified void setDateTime(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { }
        @Modified void setDayOfMonth(int arg0) { }
        @Modified void setDayOfWeek(int arg0) { }
        @Modified void setDayOfYear(int arg0) { }
        @Modified void setHourOfDay(int arg0) { }
        @Modified void setMillisOfDay(int arg0) { }
        @Modified void setMillisOfSecond(int arg0) { }
        @Modified void setMinuteOfDay(int arg0) { }
        @Modified void setMinuteOfHour(int arg0) { }
        @Modified void setMonthOfYear(int arg0) { }
        @Modified void setSecondOfDay(int arg0) { }
        @Modified void setSecondOfMinute(int arg0) { }
        @Modified void setTime(int arg0, int arg1, int arg2, int arg3) { }
        @Modified void setWeekOfWeekyear(int arg0) { }
        @Modified void setWeekyear(int arg0) { }
        @Modified void setYear(int arg0) { }
    }

    //public interface ReadWritableInstant implements ReadableInstant
    @FinalFields
    @Independent(absent = true)
    class ReadWritableInstant$ {
        @Modified void add(long arg0) { }
        @Modified void add(@Independent @NotModified DurationFieldType arg0, int arg1) { }
        @Modified void add(@Independent @NotModified ReadableDuration arg0) { }
        @Modified void add(@Independent @NotModified ReadableDuration arg0, int arg1) { }
        @Modified void add(@Independent @NotModified ReadablePeriod arg0) { }
        @Modified void add(@Independent @NotModified ReadablePeriod arg0, int arg1) { }
        @Modified void set(@Independent @NotModified DateTimeFieldType arg0, int arg1) { }
        @Modified void setChronology(@Independent(absent = true) @NotModified Chronology arg0) { }
        @Modified void setMillis(long arg0) { }
        @Modified void setMillis(@Independent @NotModified ReadableInstant arg0) { }
        @Modified void setZone(@Independent @NotModified DateTimeZone arg0) { }
        @Modified void setZoneRetainFields(@Independent @NotModified DateTimeZone arg0) { }
    }

    //public interface ReadWritableInterval implements ReadableInterval
    @FinalFields
    @Independent(absent = true)
    class ReadWritableInterval$ {
        @Modified void setChronology(@Independent(absent = true) @NotModified Chronology arg0) { }
        @Modified void setDurationAfterStart(@Independent @NotModified ReadableDuration arg0) { }
        @Modified void setDurationBeforeEnd(@Independent @NotModified ReadableDuration arg0) { }
        @Modified void setEnd(@Independent @NotModified ReadableInstant arg0) { }
        @Modified void setEndMillis(long arg0) { }
        @Modified void setInterval(long arg0, long arg1) { }
        @Modified
        void setInterval(
            @Independent(absent = true) @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { }
        @Modified void setInterval(@Independent(absent = true) @NotModified ReadableInterval arg0) { }
        @Modified void setPeriodAfterStart(@Independent @NotModified ReadablePeriod arg0) { }
        @Modified void setPeriodBeforeEnd(@Independent @NotModified ReadablePeriod arg0) { }
        @Modified void setStart(@Independent @NotModified ReadableInstant arg0) { }
        @Modified void setStartMillis(long arg0) { }
    }

    //public interface ReadWritablePeriod implements ReadablePeriod
    @FinalFields
    @Independent(absent = true)
    class ReadWritablePeriod$ {
        @Modified void add(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        @Modified void add(@Independent @NotModified DurationFieldType arg0, int arg1) { }
        @Modified void add(@Independent @NotModified ReadableInterval arg0) { }
        @Modified void add(@Independent @NotModified ReadablePeriod arg0) { }
        @Modified void addDays(int arg0) { }
        @Modified void addHours(int arg0) { }
        @Modified void addMillis(int arg0) { }
        @Modified void addMinutes(int arg0) { }
        @Modified void addMonths(int arg0) { }
        @Modified void addSeconds(int arg0) { }
        @Modified void addWeeks(int arg0) { }
        @Modified void addYears(int arg0) { }
        @Modified void clear() { }
        @Modified void set(@Independent @NotModified DurationFieldType arg0, int arg1) { }
        @Modified void setDays(int arg0) { }
        @Modified void setHours(int arg0) { }
        @Modified void setMillis(int arg0) { }
        @Modified void setMinutes(int arg0) { }
        @Modified void setMonths(int arg0) { }
        @Modified void setPeriod(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6, int arg7) { }
        @Modified void setPeriod(@Independent @NotModified ReadableInterval arg0) { }
        @Modified void setPeriod(@Independent @NotModified ReadablePeriod arg0) { }
        @Modified void setSeconds(int arg0) { }
        @Modified void setValue(int arg0, int arg1) { }
        @Modified void setWeeks(int arg0) { }
        @Modified void setYears(int arg0) { }
    }

    //public interface ReadableDateTime implements ReadableInstant
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadableDateTime$ {
        @NotModified int getCenturyOfEra() { return 0; }
        @NotModified int getDayOfMonth() { return 0; }
        @NotModified int getDayOfWeek() { return 0; }
        @NotModified int getDayOfYear() { return 0; }
        @NotModified int getEra() { return 0; }
        @NotModified int getHourOfDay() { return 0; }
        @NotModified int getMillisOfDay() { return 0; }
        @NotModified int getMillisOfSecond() { return 0; }
        @NotModified int getMinuteOfDay() { return 0; }
        @NotModified int getMinuteOfHour() { return 0; }
        @NotModified int getMonthOfYear() { return 0; }
        @NotModified int getSecondOfDay() { return 0; }
        @NotModified int getSecondOfMinute() { return 0; }
        @NotModified int getWeekOfWeekyear() { return 0; }
        @NotModified int getWeekyear() { return 0; }
        @NotModified int getYear() { return 0; }
        @NotModified int getYearOfCentury() { return 0; }
        @NotModified int getYearOfEra() { return 0; }
        @Independent @NotModified DateTime toDateTime() { return null; }
        @Independent(absent = true) @NotModified MutableDateTime toMutableDateTime() { return null; }
        @UnmodifiableView @NotModified String toString(String arg0) { return null; }
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }
    }

    //public interface ReadableDuration implements Comparable<ReadableDuration>
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(hc = true)
    class ReadableDuration$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @NotModified long getMillis() { return 0L; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isEqual(@Independent @NotModified ReadableDuration arg0) { return false; }
        @NotModified boolean isLongerThan(@Independent @NotModified ReadableDuration arg0) { return false; }
        @NotModified boolean isShorterThan(@Independent @NotModified ReadableDuration arg0) { return false; }
        @Independent @NotModified Duration toDuration() { return null; }
        @Independent @NotModified Period toPeriod() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public interface ReadableInstant implements Comparable<ReadableInstant>
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadableInstant$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @NotModified int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }
        @Independent(absent = true) @NotModified Chronology getChronology() { return null; }
        @NotModified long getMillis() { return 0L; }
        @Independent @NotModified DateTimeZone getZone() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAfter(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isBefore(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isEqual(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @UnmodifiableView @Independent @NotModified Instant toInstant() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public interface ReadableInterval
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadableInterval$ {
        @NotModified boolean contains(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean contains(@Independent @NotModified ReadableInterval arg0) { return false; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @Independent(absent = true) @NotModified Chronology getChronology() { return null; }
        @Independent(absent = true) @NotModified DateTime getEnd() { return null; }
        @NotModified long getEndMillis() { return 0L; }
        @Independent(absent = true) @NotModified DateTime getStart() { return null; }
        @NotModified long getStartMillis() { return 0L; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isAfter(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isAfter(@Independent @NotModified ReadableInterval arg0) { return false; }
        @NotModified boolean isBefore(@Independent @NotModified ReadableInstant arg0) { return false; }
        @NotModified boolean isBefore(@Independent @NotModified ReadableInterval arg0) { return false; }
        @NotModified boolean overlaps(@Independent @NotModified ReadableInterval arg0) { return false; }
        @Independent @NotModified Duration toDuration() { return null; }
        @NotModified long toDurationMillis() { return 0L; }
        @Independent(absent = true) @NotModified Interval toInterval() { return null; }
        @Independent(absent = true) @NotModified MutableInterval toMutableInterval() { return null; }
        @Independent @NotModified Period toPeriod() { return null; }
        @Independent @NotModified Period toPeriod(@Independent @NotModified PeriodType arg0) { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public interface ReadablePartial implements Comparable<ReadablePartial>
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadablePartial$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @NotModified int get(@Independent @NotModified DateTimeFieldType arg0) { return 0; }
        @Independent(absent = true) @NotModified Chronology getChronology() { return null; }
        @Independent @NotModified DateTimeField getField(int arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFieldType getFieldType(int arg0) { return null; }
        @NotModified int getValue(int arg0) { return 0; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isSupported(@Independent @NotModified DateTimeFieldType arg0) { return false; }
        @NotModified int size() { return 0; }
        @Independent @NotModified DateTime toDateTime(@Independent @NotModified ReadableInstant arg0) { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public interface ReadablePeriod
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class ReadablePeriod$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified @Nullable Object arg0) { return false; }
        @NotModified int get(@Independent @NotModified DurationFieldType arg0) { return 0; }
        @UnmodifiableView @Independent @NotModified DurationFieldType getFieldType(int arg0) { return null; }
        @Independent(absent = true) @NotModified PeriodType getPeriodType() { return null; }
        @NotModified int getValue(int arg0) { return 0; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isSupported(@Independent @NotModified DurationFieldType arg0) { return false; }
        @NotModified int size() { return 0; }
        @Independent @NotModified MutablePeriod toMutablePeriod() { return null; }
        @Independent @NotModified Period toPeriod() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }
    }

    //public final class Seconds extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Seconds$ {
        @Independent @NotModified static final Seconds MAX_VALUE = null;
        @Independent @NotModified static final Seconds MIN_VALUE = null;
        @Independent @NotModified static final Seconds ONE = null;
        @Independent @NotModified static final Seconds THREE = null;
        @Independent @NotModified static final Seconds TWO = null;
        @Independent(absent = true) @NotModified static final Seconds ZERO = null;
        @Independent(hc = true) @NotModified Seconds dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }

        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified int getSeconds() { return 0; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Seconds arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Seconds arg0) { return false; }
        @Independent(hc = true) @NotModified Seconds minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Seconds minus(@Independent @NotModified Seconds arg0) { return null; }
        @Independent(hc = true) @NotModified Seconds multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Seconds negated() { return null; }
        @Independent(hc = true) @NotModified static Seconds parseSeconds(String arg0) { return null; }
        @Independent(hc = true) @NotModified Seconds plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Seconds plus(@Independent @NotModified Seconds arg0) { return null; }
        @Independent(hc = true) @NotModified static Seconds seconds(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Seconds secondsBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Seconds secondsBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Seconds secondsIn(@Independent @NotModified ReadableInterval arg0) { return null; }

        @Independent(hc = true) @NotModified
        static Seconds standardSecondsIn(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Weeks toStandardWeeks() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public final class TimeOfDay extends BasePartial implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class TimeOfDay$ {
        static final int HOUR_OF_DAY = 0;
        @Independent @NotModified static final TimeOfDay MIDNIGHT = null;
        static final int MILLIS_OF_SECOND = 0;
        static final int MINUTE_OF_HOUR = 0;
        static final int SECOND_OF_MINUTE = 0;
        //public static class Property extends AbstractPartialFieldProperty implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified TimeOfDay addNoWrapToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified TimeOfDay addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified TimeOfDay addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractPartialFieldProperty
            @NotModified
            int get() { return 0; }

            //override from org.joda.time.field.AbstractPartialFieldProperty
            @Independent @NotModified
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iTimeOfDay") TimeOfDay getTimeOfDay() { return null; }
            @Independent(hc = true) @NotModified TimeOfDay setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            TimeOfDay setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified TimeOfDay setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified TimeOfDay withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified TimeOfDay withMinimumValue() { return null; }
        }
        TimeOfDay$() { }
        TimeOfDay$(@Independent @NotModified Object arg0) { }
        TimeOfDay$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        TimeOfDay$(int arg0, int arg1) { }
        TimeOfDay$(int arg0, int arg1, int arg2) { }
        TimeOfDay$(int arg0, int arg1, int arg2, int arg3) { }
        TimeOfDay$(int arg0, int arg1, int arg2, int arg3, @Independent(hc = true) @NotModified Chronology arg4) { }
        TimeOfDay$(int arg0, int arg1, int arg2, @Independent(hc = true) @NotModified Chronology arg3) { }
        TimeOfDay$(int arg0, int arg1, @Independent(hc = true) @NotModified Chronology arg2) { }
        TimeOfDay$(long arg0) { }
        TimeOfDay$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        TimeOfDay$(@Independent(hc = true) @NotModified Chronology arg0) { }
        TimeOfDay$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent @NotModified
        static TimeOfDay fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }
        @Independent @NotModified static TimeOfDay fromDateFields(@Independent @NotModified Date arg0) { return null; }
        @Independent @NotModified static TimeOfDay fromMillisOfDay(long arg0) { return null; }
        @Independent @NotModified
        static TimeOfDay fromMillisOfDay(long arg0, @Independent @NotModified Chronology arg1) { return null; }

        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified
        DateTimeFieldType[] getFieldTypes() { return null; }
        @NotModified int getHourOfDay() { return 0; }
        @NotModified int getMillisOfSecond() { return 0; }
        @NotModified int getMinuteOfHour() { return 0; }
        @NotModified int getSecondOfMinute() { return 0; }
        @Independent @NotModified TimeOfDay.Property hourOfDay() { return null; }
        @Independent @NotModified TimeOfDay.Property millisOfSecond() { return null; }
        @Independent(hc = true) @NotModified
        TimeOfDay minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay minusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay minusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay minusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay minusSeconds(int arg0) { return null; }
        @Independent @NotModified TimeOfDay.Property minuteOfHour() { return null; }
        @Independent(hc = true) @NotModified
        TimeOfDay plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay plusHours(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay plusMillis(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay plusMinutes(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay plusSeconds(int arg0) { return null; }
        @Independent @NotModified
        TimeOfDay.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }
        @Independent @NotModified TimeOfDay.Property secondOfMinute() { return null; }
        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent(hc = true) @NotModified DateTime toDateTimeToday() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeToday(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime toLocalTime() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        @Independent(hc = true) @NotModified
        TimeOfDay withChronologyRetainFields(@Independent @NotModified Chronology arg0) { return null; }

        @Independent(hc = true) @NotModified
        TimeOfDay withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        TimeOfDay withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay withHourOfDay(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay withMillisOfSecond(int arg0) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay withMinuteOfHour(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        TimeOfDay withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified TimeOfDay withSecondOfMinute(int arg0) { return null; }
    }

    //public final class Weeks extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Weeks$ {
        @Independent @NotModified static final Weeks MAX_VALUE = null;
        @Independent @NotModified static final Weeks MIN_VALUE = null;
        @Independent @NotModified static final Weeks ONE = null;
        @Independent @NotModified static final Weeks THREE = null;
        @Independent @NotModified static final Weeks TWO = null;
        @Independent(absent = true) @NotModified static final Weeks ZERO = null;
        @Independent(hc = true) @NotModified Weeks dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }

        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified int getWeeks() { return 0; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Weeks arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Weeks arg0) { return false; }
        @Independent(hc = true) @NotModified Weeks minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Weeks minus(@Independent @NotModified Weeks arg0) { return null; }
        @Independent(hc = true) @NotModified Weeks multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Weeks negated() { return null; }
        @Independent(hc = true) @NotModified static Weeks parseWeeks(String arg0) { return null; }
        @Independent(hc = true) @NotModified Weeks plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Weeks plus(@Independent @NotModified Weeks arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Weeks standardWeeksIn(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent @NotModified Days toStandardDays() { return null; }
        @Independent @NotModified Duration toStandardDuration() { return null; }
        @Independent @NotModified Hours toStandardHours() { return null; }
        @Independent @NotModified Minutes toStandardMinutes() { return null; }
        @Independent @NotModified Seconds toStandardSeconds() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @Independent(hc = true) @NotModified static Weeks weeks(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Weeks weeksBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Weeks weeksBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Weeks weeksIn(@Independent @NotModified ReadableInterval arg0) { return null; }
    }

    //public final class YearMonth extends BasePartial implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class YearMonth$ {
        static final int MONTH_OF_YEAR = 0;
        static final int YEAR = 0;
        //public static class Property extends AbstractPartialFieldProperty implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified YearMonth addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified YearMonth addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractPartialFieldProperty
            @NotModified
            int get() { return 0; }

            //override from org.joda.time.field.AbstractPartialFieldProperty
            @Independent @NotModified
            DateTimeField getField() { return null; }
            @Independent(hc = true) @NotModified @GetSet("iBase") YearMonth getYearMonth() { return null; }
            @Independent(hc = true) @NotModified YearMonth setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            YearMonth setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified YearMonth setCopy(int arg0) { return null; }
        }
        YearMonth$() { }
        YearMonth$(@Independent @NotModified Object arg0) { }
        YearMonth$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        YearMonth$(int arg0, int arg1) { }
        YearMonth$(int arg0, int arg1, @Independent(hc = true) @NotModified Chronology arg2) { }
        YearMonth$(long arg0) { }
        YearMonth$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        YearMonth$(@Independent(hc = true) @NotModified Chronology arg0) { }
        YearMonth$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent @NotModified
        static YearMonth fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }
        @Independent @NotModified static YearMonth fromDateFields(@Independent @NotModified Date arg0) { return null; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified
        DateTimeFieldType[] getFieldTypes() { return null; }
        @NotModified int getMonthOfYear() { return 0; }
        @NotModified int getYear() { return 0; }
        @Independent(hc = true) @NotModified
        YearMonth minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonth minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonth minusYears(int arg0) { return null; }
        @Independent @NotModified YearMonth.Property monthOfYear() { return null; }
        @Independent @NotModified static YearMonth now() { return null; }
        @Independent @NotModified static YearMonth now(@Independent @NotModified Chronology arg0) { return null; }
        @Independent @NotModified static YearMonth now(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent @NotModified static YearMonth parse(String arg0) { return null; }
        @Independent @NotModified
        static YearMonth parse(String arg0, @Independent @NotModified DateTimeFormatter arg1) { return null; }

        @Independent(hc = true) @NotModified
        YearMonth plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonth plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonth plusYears(int arg0) { return null; }
        @Independent @NotModified
        YearMonth.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent @NotModified Interval toInterval() { return null; }
        @Independent @NotModified Interval toInterval(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate(int arg0) { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.base.BasePartial
        @UnmodifiableView @NotModified
        String toString(String arg0) { return null; }

        //override from org.joda.time.base.BasePartial
        @UnmodifiableView @NotModified
        String toString(String arg0, @Independent @NotModified Locale arg1) { return null; }

        @Independent(hc = true) @NotModified
        YearMonth withChronologyRetainFields(@Independent @NotModified Chronology arg0) { return null; }

        @Independent(hc = true) @NotModified
        YearMonth withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        YearMonth withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified YearMonth withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        YearMonth withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified YearMonth withYear(int arg0) { return null; }
        @Independent @NotModified YearMonth.Property year() { return null; }
    }

    //public final class YearMonthDay extends BasePartial implements ReadablePartial, Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class YearMonthDay$ {
        static final int DAY_OF_MONTH = 0;
        static final int MONTH_OF_YEAR = 0;
        static final int YEAR = 0;
        //public static class Property extends AbstractPartialFieldProperty implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class Property {
            @Independent(hc = true) @NotModified YearMonthDay addToCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified YearMonthDay addWrapFieldToCopy(int arg0) { return null; }
            //override from org.joda.time.field.AbstractPartialFieldProperty
            @NotModified
            int get() { return 0; }

            //override from org.joda.time.field.AbstractPartialFieldProperty
            @Independent @NotModified
            DateTimeField getField() { return null; }

            @Independent(hc = true) @NotModified @GetSet("iYearMonthDay")
            YearMonthDay getYearMonthDay() { return null; }
            @Independent(hc = true) @NotModified YearMonthDay setCopy(String arg0) { return null; }
            @Independent(hc = true) @NotModified
            YearMonthDay setCopy(String arg0, @Independent @NotModified Locale arg1) { return null; }
            @Independent(hc = true) @NotModified YearMonthDay setCopy(int arg0) { return null; }
            @Independent(hc = true) @NotModified YearMonthDay withMaximumValue() { return null; }
            @Independent(hc = true) @NotModified YearMonthDay withMinimumValue() { return null; }
        }
        YearMonthDay$() { }
        YearMonthDay$(@Independent @NotModified Object arg0) { }
        YearMonthDay$(@Independent @NotModified Object arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        YearMonthDay$(int arg0, int arg1, int arg2) { }
        YearMonthDay$(int arg0, int arg1, int arg2, @Independent(hc = true) @NotModified Chronology arg3) { }
        YearMonthDay$(long arg0) { }
        YearMonthDay$(long arg0, @Independent(hc = true) @NotModified Chronology arg1) { }
        YearMonthDay$(@Independent(hc = true) @NotModified Chronology arg0) { }
        YearMonthDay$(@Independent @NotModified DateTimeZone arg0) { }
        @Independent @NotModified YearMonthDay.Property dayOfMonth() { return null; }
        @Independent @NotModified
        static YearMonthDay fromCalendarFields(@Independent @NotModified Calendar arg0) { return null; }

        @Independent @NotModified
        static YearMonthDay fromDateFields(@Independent @NotModified Date arg0) { return null; }
        @NotModified int getDayOfMonth() { return 0; }
        //override from org.joda.time.ReadablePartial, org.joda.time.base.AbstractPartial
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeFieldType getFieldType(int arg0) { return null; }

        //override from org.joda.time.base.AbstractPartial
        @Independent(hc = true) @NotModified
        DateTimeFieldType[] getFieldTypes() { return null; }
        @NotModified int getMonthOfYear() { return 0; }
        @NotModified int getYear() { return 0; }
        @Independent(hc = true) @NotModified
        YearMonthDay minus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay minusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay minusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay minusYears(int arg0) { return null; }
        @Independent @NotModified YearMonthDay.Property monthOfYear() { return null; }
        @Independent(hc = true) @NotModified
        YearMonthDay plus(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay plusDays(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay plusMonths(int arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay plusYears(int arg0) { return null; }
        @Independent @NotModified
        YearMonthDay.Property property(@Independent @NotModified DateTimeFieldType arg0) { return null; }

        //override from org.joda.time.ReadablePartial
        @NotModified
        int size() { return 0; }
        @Independent(hc = true) @NotModified DateMidnight toDateMidnight() { return null; }
        @Independent(hc = true) @NotModified
        DateMidnight toDateMidnight(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified TimeOfDay arg0) { return null; }

        @Independent(hc = true) @NotModified
        DateTime toDateTime(@Independent @NotModified TimeOfDay arg0, @Independent @NotModified DateTimeZone arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified DateTime toDateTimeAtCurrentTime() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeAtCurrentTime(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTime toDateTimeAtMidnight() { return null; }
        @Independent(hc = true) @NotModified
        DateTime toDateTimeAtMidnight(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified Interval toInterval() { return null; }
        @Independent(hc = true) @NotModified
        Interval toInterval(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDate toLocalDate() { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePartial
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        @Independent(hc = true) @NotModified
        YearMonthDay withChronologyRetainFields(@Independent @NotModified Chronology arg0) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay withDayOfMonth(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        YearMonthDay withField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { return null; }

        @Independent(hc = true) @NotModified
        YearMonthDay withFieldAdded(@Independent @NotModified DurationFieldType arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay withMonthOfYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        YearMonthDay withPeriodAdded(@Independent @NotModified ReadablePeriod arg0, int arg1) { return null; }
        @Independent(hc = true) @NotModified YearMonthDay withYear(int arg0) { return null; }
        @Independent @NotModified YearMonthDay.Property year() { return null; }
    }

    //public final class Years extends BaseSingleFieldPeriod
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class Years$ {
        @Independent @NotModified static final Years MAX_VALUE = null;
        @Independent @NotModified static final Years MIN_VALUE = null;
        @Independent @NotModified static final Years ONE = null;
        @Independent @NotModified static final Years THREE = null;
        @Independent @NotModified static final Years TWO = null;
        @Independent(absent = true) @NotModified static final Years ZERO = null;
        @Independent(hc = true) @NotModified Years dividedBy(int arg0) { return null; }
        //override from org.joda.time.base.BaseSingleFieldPeriod
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getFieldType() { return null; }

        //override from org.joda.time.ReadablePeriod, org.joda.time.base.BaseSingleFieldPeriod
        @Independent @NotModified
        PeriodType getPeriodType() { return null; }
        @NotModified int getYears() { return 0; }
        @NotModified boolean isGreaterThan(@Independent @NotModified Years arg0) { return false; }
        @NotModified boolean isLessThan(@Independent @NotModified Years arg0) { return false; }
        @Independent(hc = true) @NotModified Years minus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Years minus(@Independent @NotModified Years arg0) { return null; }
        @Independent(hc = true) @NotModified Years multipliedBy(int arg0) { return null; }
        @Independent(hc = true) @NotModified Years negated() { return null; }
        @Independent(hc = true) @NotModified static Years parseYears(String arg0) { return null; }
        @Independent(hc = true) @NotModified Years plus(int arg0) { return null; }
        @Independent(hc = true) @NotModified Years plus(@Independent @NotModified Years arg0) { return null; }
        //override from java.lang.Object, org.joda.time.ReadablePeriod
        @UnmodifiableView @NotModified
        public String toString() { return null; }
        @Independent(hc = true) @NotModified static Years years(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        static Years yearsBetween(
            @Independent @NotModified ReadableInstant arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Years yearsBetween(
            @Independent @NotModified ReadablePartial arg0,
            @Independent @NotModified ReadablePartial arg1) { return null; }

        @Independent(hc = true) @NotModified
        static Years yearsIn(@Independent @NotModified ReadableInterval arg0) { return null; }
    }
}
