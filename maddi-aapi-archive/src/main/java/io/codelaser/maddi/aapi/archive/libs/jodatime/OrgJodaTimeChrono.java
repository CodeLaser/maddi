package io.codelaser.maddi.aapi.archive.libs.jodatime;
import org.joda.time.*;
import org.joda.time.chrono.*;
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
public class OrgJodaTimeChrono {
    public static final String PACKAGE_NAME = "org.joda.time.chrono";
    //public abstract class AssembledChronology extends BaseChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class AssembledChronology$ {
        //public static final class Fields
        //EXPECTED no immutability claim -- computed see the hint, annotated -- mutable: assemble and copyFieldsFrom fill it while a chronology is built (notes-table.md)
        @Container
        @Independent(absent = true)
        class Fields {
            @Independent(absent = true) DurationField centuries;
            @Independent(absent = true) DateTimeField centuryOfEra;
            @Independent(absent = true) DateTimeField clockhourOfDay;
            @Independent(absent = true) DateTimeField clockhourOfHalfday;
            @Independent(absent = true) DateTimeField dayOfMonth;
            @Independent(absent = true) DateTimeField dayOfWeek;
            @Independent(absent = true) DateTimeField dayOfYear;
            @Independent(absent = true) DurationField days;
            @Independent(absent = true) DateTimeField era;
            @Independent(absent = true) DurationField eras;
            @Independent(absent = true) DateTimeField halfdayOfDay;
            @Independent(absent = true) DurationField halfdays;
            @Independent(absent = true) DateTimeField hourOfDay;
            @Independent(absent = true) DateTimeField hourOfHalfday;
            @Independent(absent = true) DurationField hours;
            @Independent(absent = true) DurationField millis;
            @Independent(absent = true) DateTimeField millisOfDay;
            @Independent(absent = true) DateTimeField millisOfSecond;
            @Independent(absent = true) DateTimeField minuteOfDay;
            @Independent(absent = true) DateTimeField minuteOfHour;
            @Independent(absent = true) DurationField minutes;
            @Independent(absent = true) DateTimeField monthOfYear;
            @Independent(absent = true) DurationField months;
            @Independent(absent = true) DateTimeField secondOfDay;
            @Independent(absent = true) DateTimeField secondOfMinute;
            @Independent(absent = true) DurationField seconds;
            @Independent(absent = true) DateTimeField weekOfWeekyear;
            @Independent(absent = true) DurationField weeks;
            @Independent(absent = true) DateTimeField weekyear;
            @Independent(absent = true) DateTimeField weekyearOfCentury;
            @Independent(absent = true) DurationField weekyears;
            @Independent(absent = true) DateTimeField year;
            @Independent(absent = true) DateTimeField yearOfCentury;
            @Independent(absent = true) DateTimeField yearOfEra;
            @Independent(absent = true) DurationField years;
            @Modified void copyFieldsFrom(@Independent @NotModified Chronology arg0) { }
        }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iCenturies")
        DurationField centuries() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iCenturyOfEra")
        DateTimeField centuryOfEra() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iClockhourOfDay")
        DateTimeField clockhourOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iClockhourOfHalfday")
        DateTimeField clockhourOfHalfday() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iDayOfMonth")
        DateTimeField dayOfMonth() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iDayOfWeek")
        DateTimeField dayOfWeek() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iDayOfYear")
        DateTimeField dayOfYear() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iDays")
        DurationField days() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iEra")
        DateTimeField era() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iEras")
        DurationField eras() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(long arg0, int arg1, int arg2, int arg3, int arg4) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        DateTimeZone getZone() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iHalfdayOfDay")
        DateTimeField halfdayOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iHalfdays")
        DurationField halfdays() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iHourOfDay")
        DateTimeField hourOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iHourOfHalfday")
        DateTimeField hourOfHalfday() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iHours")
        DurationField hours() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMillis")
        DurationField millis() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMillisOfDay")
        DateTimeField millisOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMillisOfSecond")
        DateTimeField millisOfSecond() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMinuteOfDay")
        DateTimeField minuteOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMinuteOfHour")
        DateTimeField minuteOfHour() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMinutes")
        DurationField minutes() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMonthOfYear")
        DateTimeField monthOfYear() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iMonths")
        DurationField months() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iSecondOfDay")
        DateTimeField secondOfDay() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iSecondOfMinute")
        DateTimeField secondOfMinute() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iSeconds")
        DurationField seconds() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iWeekOfWeekyear")
        DateTimeField weekOfWeekyear() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iWeeks")
        DurationField weeks() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iWeekyear")
        DateTimeField weekyear() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iWeekyearOfCentury")
        DateTimeField weekyearOfCentury() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iWeekyears")
        DurationField weekyears() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iYear")
        DateTimeField year() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iYearOfCentury")
        DateTimeField yearOfCentury() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iYearOfEra")
        DateTimeField yearOfEra() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified @GetSet("iYears")
        DurationField years() { return null; }
    }

    //public abstract class BaseChronology extends Chronology implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class BaseChronology$ {
        //override from org.joda.time.Chronology
        @NotModified
        long add(long arg0, long arg1, int arg2) { return 0L; }

        //override from org.joda.time.Chronology
        @NotModified
        long add(@Independent @NotModified ReadablePeriod arg0, long arg1, int arg2) { return 0L; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField centuries() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField centuryOfEra() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField clockhourOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField clockhourOfHalfday() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField dayOfMonth() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField dayOfWeek() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField dayOfYear() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField days() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField era() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField eras() { return null; }

        //override from org.joda.time.Chronology
        @Independent @NotModified
        int[] get(@Independent @NotModified ReadablePartial arg0, long arg1) { return null; }

        //override from org.joda.time.Chronology
        @Independent @NotModified
        int[] get(@Independent @NotModified ReadablePeriod arg0, long arg1) { return null; }

        //override from org.joda.time.Chronology
        @Independent @NotModified
        int[] get(@Independent @NotModified ReadablePeriod arg0, long arg1, long arg2) { return null; }

        //override from org.joda.time.Chronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }

        //override from org.joda.time.Chronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }

        //override from org.joda.time.Chronology
        @NotModified
        long getDateTimeMillis(long arg0, int arg1, int arg2, int arg3, int arg4) { return 0L; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeZone getZone() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField halfdayOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField halfdays() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField hourOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField hourOfHalfday() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField hours() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField millis() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField millisOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField millisOfSecond() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField minuteOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField minuteOfHour() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField minutes() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField monthOfYear() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField months() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField secondOfDay() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField secondOfMinute() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField seconds() { return null; }

        //override from org.joda.time.Chronology
        @NotModified
        long set(@Independent @NotModified ReadablePartial arg0, long arg1) { return 0L; }

        //override from java.lang.Object, org.joda.time.Chronology
        @UnmodifiableView @NotModified @NotNull
        public String toString() { return null; }

        //override from org.joda.time.Chronology
        @NotModified
        void validate(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified int[] arg1) { }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField weekOfWeekyear() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField weeks() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField weekyear() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField weekyearOfCentury() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField weekyears() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent(hc = true) @NotModified DateTimeZone arg0) { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField year() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField yearOfCentury() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DateTimeField yearOfEra() { return null; }

        //override from org.joda.time.Chronology
        @Independent(hc = true) @NotModified
        DurationField years() { return null; }
    }

    //public final class BuddhistChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class BuddhistChronology$ {
        static final int BE = 0;
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @Independent(hc = true) @NotModified static BuddhistChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static BuddhistChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified static BuddhistChronology getInstanceUTC() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class CopticChronology extends BasicFixedMonthChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class CopticChronology$ {
        static final int AM = 0;
        @Independent(hc = true) @NotModified static CopticChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static CopticChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static CopticChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0, int arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified static CopticChronology getInstanceUTC() { return null; }
        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class EthiopicChronology extends BasicFixedMonthChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class EthiopicChronology$ {
        static final int EE = 0;
        @Independent(hc = true) @NotModified static EthiopicChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static EthiopicChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static EthiopicChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0, int arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified static EthiopicChronology getInstanceUTC() { return null; }
        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class GJChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class GJChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }
        @Independent(hc = true) @NotModified @GetSet("iCutoverInstant") Instant getGregorianCutover() { return null; }
        @Independent(hc = true) @NotModified static GJChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static GJChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static GJChronology getInstance(@Independent @NotModified DateTimeZone arg0, long arg1, int arg2) { return null; }

        @Independent(hc = true) @NotModified
        static GJChronology getInstance(
            @Independent @NotModified DateTimeZone arg0,
            @Independent @NotModified ReadableInstant arg1) { return null; }

        @Independent(hc = true) @NotModified
        static GJChronology getInstance(
            @Independent @NotModified DateTimeZone arg0,
            @Independent @NotModified ReadableInstant arg1,
            int arg2) { return null; }
        @Independent(hc = true) @NotModified static GJChronology getInstanceUTC() { return null; }
        @NotModified int getMinimumDaysInFirstWeek() { return 0; }
        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @Independent @NotModified
        DateTimeZone getZone() { return null; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class GregorianChronology extends BasicGJChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class GregorianChronology$ {
        @Independent(hc = true) @NotModified static GregorianChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static GregorianChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static GregorianChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0, int arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified static GregorianChronology getInstanceUTC() { return null; }
        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class ISOChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class ISOChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @Independent(hc = true) @NotModified static ISOChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static ISOChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified static ISOChronology getInstanceUTC() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent(hc = true) @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class IslamicChronology extends BasicChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class IslamicChronology$ {
        static final int AH = 0;
        @Independent(hc = true)
        @NotModified
        static final IslamicChronology.LeapYearPatternType LEAP_YEAR_15_BASED = null;

        @Independent(hc = true)
        @NotModified
        static final IslamicChronology.LeapYearPatternType LEAP_YEAR_16_BASED = null;

        @Independent(hc = true)
        @NotModified
        static final IslamicChronology.LeapYearPatternType LEAP_YEAR_HABASH_AL_HASIB = null;

        @Independent(hc = true)
        @NotModified
        static final IslamicChronology.LeapYearPatternType LEAP_YEAR_INDIAN = null;

        //public static class LeapYearPatternType implements Serializable
        //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
        @ImmutableContainer(hc = true)
        class LeapYearPatternType {
            //override from java.lang.Object
            @NotModified
            public boolean equals(@Independent @NotModified Object arg0) { return false; }

            //override from java.lang.Object
            @NotModified @GetSet("index")
            public int hashCode() { return 0; }
        }

        //override from java.lang.Object, org.joda.time.chrono.BasicChronology
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @Independent(hc = true) @NotModified static IslamicChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static IslamicChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static IslamicChronology getInstance(
            @Independent(hc = true) @NotModified DateTimeZone arg0,
            @Independent @NotModified IslamicChronology.LeapYearPatternType arg1) { return null; }
        @Independent(hc = true) @NotModified static IslamicChronology getInstanceUTC() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iLeapYears")
        IslamicChronology.LeapYearPatternType getLeapYearPatternType() { return null; }

        //override from java.lang.Object, org.joda.time.chrono.BasicChronology
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class JulianChronology extends BasicGJChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class JulianChronology$ {
        @Independent(hc = true) @NotModified static JulianChronology getInstance() { return null; }
        @Independent(hc = true) @NotModified
        static JulianChronology getInstance(@Independent @NotModified DateTimeZone arg0) { return null; }

        @Independent(hc = true) @NotModified
        static JulianChronology getInstance(@Independent(hc = true) @NotModified DateTimeZone arg0, int arg1) {
            return null;
        }
        @Independent(hc = true) @NotModified static JulianChronology getInstanceUTC() { return null; }
        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class LenientChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class LenientChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @Independent @NotModified
        static LenientChronology getInstance(@Independent @NotModified Chronology arg0) { return null; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class LimitChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class LimitChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @Identity @NotModified
        long getDateTimeMillis(long arg0, int arg1, int arg2, int arg3, int arg4) { return 0L; }

        @Independent @NotModified
        static LimitChronology getInstance(
            @Independent @NotModified Chronology arg0,
            @Independent @NotModified ReadableDateTime arg1,
            @Independent @NotModified ReadableDateTime arg2) { return null; }
        @Independent(hc = true) @NotModified @GetSet("iLowerLimit") DateTime getLowerLimit() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iUpperLimit") DateTime getUpperLimit() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class StrictChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class StrictChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        @Independent @NotModified
        static StrictChronology getInstance(@Independent @NotModified Chronology arg0) { return null; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }

    //public final class ZonedChronology extends AssembledChronology
    //annotated as EXPECTED; computed @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class ZonedChronology$ {
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(int arg0, int arg1, int arg2, int arg3, int arg4, int arg5, int arg6) { return 0L; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @NotModified
        long getDateTimeMillis(long arg0, int arg1, int arg2, int arg3, int arg4) { return 0L; }

        @Independent @NotModified
        static ZonedChronology getInstance(
            @Independent @NotModified Chronology arg0,
            @Independent @NotModified DateTimeZone arg1) { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.AssembledChronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @Independent(hc = true) @NotModified
        DateTimeZone getZone() { return null; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object, org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @UnmodifiableView @NotModified
        public String toString() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withUTC() { return null; }

        //override from org.joda.time.Chronology, org.joda.time.chrono.BaseChronology
        @Independent(hc = true) @NotModified
        Chronology withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
    }
}
