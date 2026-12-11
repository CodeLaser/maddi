package io.codelaser.maddi.aapi.archive.libs.jodatime;
import java.io.Writer;
import java.util.Collection;
import java.util.Locale;
import java.util.Map;
import org.joda.time.*;
import org.joda.time.format.*;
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
public class OrgJodaTimeFormat {
    public static final String PACKAGE_NAME = "org.joda.time.format";
    //public class DateTimeFormat
    //annotated as EXPECTED; computed @FinalFields @Independent (1) -- static factories and helpers only (notes-table.md)
    @UtilityClass
    class DateTimeFormat$ {
        @Independent(absent = true) @NotModified static DateTimeFormatter forPattern(String arg0) { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter forStyle(String arg0) { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter fullDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter fullDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter fullTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter longDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter longDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter longTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter mediumDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter mediumDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter mediumTime() { return null; }
        @UnmodifiableView @NotModified
        static String patternForStyle(String arg0, @Independent @NotModified Locale arg1) { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter shortDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter shortDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter shortTime() { return null; }
    }

    //public class DateTimeFormatter
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DateTimeFormatter$ {
        DateTimeFormatter$(
            @Independent(hc = true) @NotModified DateTimePrinter arg0,
            @Independent(hc = true) @NotModified DateTimeParser arg1) { }
        @Independent(hc = true) @NotModified @GetSet("iChrono") Chronology getChronolgy() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iChrono") Chronology getChronology() { return null; }
        @NotModified @GetSet("iDefaultYear") int getDefaultYear() { return 0; }
        @Independent @NotModified @GetSet("iLocale") Locale getLocale() { return null; }
        @Independent(hc = true) @NotModified DateTimeParser getParser() { return null; }
        @Independent @NotModified @GetSet("iPivotYear") Integer getPivotYear() { return null; }
        @Independent(hc = true) @NotModified DateTimePrinter getPrinter() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iZone") DateTimeZone getZone() { return null; }
        @NotModified @GetSet("iOffsetParsed") boolean isOffsetParsed() { return false; }
        @NotModified boolean isParser() { return false; }
        @NotModified boolean isPrinter() { return false; }
        @Independent(hc = true) @NotModified DateTime parseDateTime(String arg0) { return null; }
        @NotModified
        int parseInto(@Independent(hc = true) @Modified ReadWritableInstant arg0, String arg1, int arg2) { return 0; }
        @Independent(hc = true) @NotModified LocalDate parseLocalDate(String arg0) { return null; }
        @Independent(hc = true) @NotModified LocalDateTime parseLocalDateTime(String arg0) { return null; }
        @Independent(hc = true) @NotModified LocalTime parseLocalTime(String arg0) { return null; }
        @NotModified long parseMillis(String arg0) { return 0L; }
        @Independent(hc = true) @NotModified MutableDateTime parseMutableDateTime(String arg0) { return null; }
        @UnmodifiableView @NotModified String print(long arg0) { return null; }
        @UnmodifiableView @NotModified
        String print(@Independent(hc = true) @NotModified ReadableInstant arg0) { return null; }
        @UnmodifiableView @NotModified String print(@Independent @NotModified ReadablePartial arg0) { return null; }
        @NotModified void printTo(@Independent @Modified Appendable arg0, long arg1) { }
        @NotModified
        void printTo(@Independent @Modified Appendable arg0, @Independent(hc = true) @NotModified ReadableInstant arg1) { }

        @NotModified
        void printTo(@Independent @Modified Appendable arg0, @Independent @NotModified ReadablePartial arg1) { }
        @NotModified void printTo(@Independent @Modified StringBuffer arg0, long arg1) { }
        @NotModified
        void printTo(
            @Independent @Modified StringBuffer arg0,
            @Independent(hc = true) @NotModified ReadableInstant arg1) { }

        @NotModified
        void printTo(@Independent @Modified StringBuffer arg0, @Independent @NotModified ReadablePartial arg1) { }
        @NotModified void printTo(@Independent @Modified StringBuilder arg0, long arg1) { }
        @NotModified
        void printTo(
            @Independent @Modified StringBuilder arg0,
            @Independent(hc = true) @NotModified ReadableInstant arg1) { }

        @NotModified
        void printTo(@Independent @Modified StringBuilder arg0, @Independent @NotModified ReadablePartial arg1) { }
        @NotModified void printTo(@Independent @Modified Writer arg0, long arg1) { }
        @NotModified
        void printTo(@Independent @Modified Writer arg0, @Independent(hc = true) @NotModified ReadableInstant arg1) { }

        @NotModified
        void printTo(@Independent @Modified Writer arg0, @Independent @NotModified ReadablePartial arg1) { }

        @Independent(hc = true) @NotModified
        DateTimeFormatter withChronology(@Independent @NotModified Chronology arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFormatter withDefaultYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTimeFormatter withLocale(@Independent @NotModified Locale arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFormatter withOffsetParsed() { return null; }
        @Independent(hc = true) @NotModified
        DateTimeFormatter withPivotYear(@Independent @NotModified Integer arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFormatter withPivotYear(int arg0) { return null; }
        @Independent(hc = true) @NotModified
        DateTimeFormatter withZone(@Independent @NotModified DateTimeZone arg0) { return null; }
        @Independent(hc = true) @NotModified DateTimeFormatter withZoneUTC() { return null; }
    }

    //public class DateTimeFormatterBuilder
    @Independent
    class DateTimeFormatterBuilder$ {
        DateTimeFormatterBuilder$() { }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder append(@Independent(absent = true) @NotModified DateTimeFormatter arg0) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder append(@Independent(absent = true) @NotModified DateTimeParser arg0) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder append(@Independent(absent = true) @NotModified DateTimePrinter arg0) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder append(
            @Independent(absent = true) @NotModified DateTimePrinter arg0,
            @Independent(absent = true) @NotModified DateTimeParser arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder append(
            @Independent(absent = true) @NotModified DateTimePrinter arg0,
            @Independent(absent = true) @NotModified DateTimeParser[] arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendCenturyOfEra(int arg0, int arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendClockhourOfDay(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendClockhourOfHalfday(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendDayOfMonth(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendDayOfWeek(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendDayOfWeekShortText() { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendDayOfWeekText() { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendDayOfYear(int arg0) { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendDecimal(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            int arg1,
            int arg2) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendEraText() { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFixedDecimal(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            int arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFixedSignedDecimal(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            int arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFraction(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            int arg1,
            int arg2) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFractionOfDay(int arg0, int arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFractionOfHour(int arg0, int arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFractionOfMinute(int arg0, int arg1) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendFractionOfSecond(int arg0, int arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendHalfdayOfDayText() { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendHourOfDay(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendHourOfHalfday(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendLiteral(String arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendLiteral(char arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMillisOfDay(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMillisOfSecond(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMinuteOfDay(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMinuteOfHour(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMonthOfYear(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMonthOfYearShortText() { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendMonthOfYearText() { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendOptional(@Independent @NotModified DateTimeParser arg0) { return null; }

        @Fluent @Independent @Modified @NotModified(after = "iFormatter")
        DateTimeFormatterBuilder appendPattern(String arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendSecondOfDay(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendSecondOfMinute(int arg0) { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendShortText(@Independent(hc = true) @NotModified DateTimeFieldType arg0) {
            return null;
        }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendSignedDecimal(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            int arg1,
            int arg2) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendText(@Independent(hc = true) @NotModified DateTimeFieldType arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendTimeZoneId() { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendTimeZoneName() { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTimeZoneName(
            @Independent(absent = true) @NotModified Map<String, DateTimeZone> arg0) { return null; }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTimeZoneOffset(String arg0, String arg1, boolean arg2, int arg3, int arg4) {
            return null;
        }

        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTimeZoneOffset(String arg0, boolean arg1, int arg2, int arg3) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendTimeZoneShortName() { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTimeZoneShortName(
            @Independent(absent = true) @NotModified Map<String, DateTimeZone> arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendTwoDigitWeekyear(int arg0) { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTwoDigitWeekyear(int arg0, boolean arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendTwoDigitYear(int arg0) { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendTwoDigitYear(int arg0, boolean arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendWeekOfWeekyear(int arg0) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendWeekyear(int arg0, int arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendYear(int arg0, int arg1) { return null; }
        @Fluent @Independent @Modified
        DateTimeFormatterBuilder appendYearOfCentury(int arg0, int arg1) { return null; }
        @Fluent @Independent @Modified DateTimeFormatterBuilder appendYearOfEra(int arg0, int arg1) { return null; }
        @Modified boolean canBuildFormatter() { return false; }
        @Modified boolean canBuildParser() { return false; }
        @Modified boolean canBuildPrinter() { return false; }
        @Modified void clear() { }
        @Independent(absent = true) @Modified DateTimeFormatter toFormatter() { return null; }
        @Independent(absent = true) @Modified DateTimeParser toParser() { return null; }
        @Independent(absent = true) @Modified DateTimePrinter toPrinter() { return null; }
    }

    //public interface DateTimeParser
    //annotated as EXPECTED; computed @FinalFields @Independent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DateTimeParser$ {
        @NotModified int estimateParsedLength() { return 0; }
        @NotModified
        int parseInto(@Independent @Modified DateTimeParserBucket arg0, String arg1, int arg2) { return 0; }
    }

    //public class DateTimeParserBucket
    @Independent(absent = true)
    class DateTimeParserBucket$ {
        DateTimeParserBucket$(
            long arg0,
            @Independent(absent = true) @NotModified Chronology arg1,
            @Independent @NotModified Locale arg2) { }

        DateTimeParserBucket$(
            long arg0,
            @Independent(absent = true) @NotModified Chronology arg1,
            @Independent @NotModified Locale arg2,
            @Independent @NotModified Integer arg3) { }

        DateTimeParserBucket$(
            long arg0,
            @Independent(absent = true) @NotModified Chronology arg1,
            @Independent @NotModified Locale arg2,
            @Independent @NotModified Integer arg3,
            int arg4) { }
        @Modified long computeMillis() { return 0L; }
        @Modified long computeMillis(boolean arg0) { return 0L; }
        @Modified long computeMillis(boolean arg0, @Independent @NotModified CharSequence arg1) { return 0L; }
        @Modified long computeMillis(boolean arg0, String arg1) { return 0L; }
        @Independent(absent = true) @NotModified @GetSet("iChrono") Chronology getChronology() { return null; }
        @Independent @NotModified @GetSet("iLocale") Locale getLocale() { return null; }
        @NotModified int getOffset() { return 0; }
        @Independent @NotModified @GetSet("iOffset") Integer getOffsetInteger() { return null; }
        @Independent @NotModified @GetSet("iPivotYear") Integer getPivotYear() { return null; }
        @Independent(absent = true) @NotModified @GetSet("iZone") DateTimeZone getZone() { return null; }
        @Modified
        long parseMillis(@Independent @NotModified DateTimeParser arg0, @Independent @NotModified CharSequence arg1) {
            return 0L;
        }
        @Modified void reset() { }
        @Modified boolean restoreState(@Independent(absent = true) @Modified Object arg0) { return false; }
        @Modified void saveField(@Independent @NotModified DateTimeField arg0, int arg1) { }
        @Modified
        void saveField(
            @Independent @NotModified DateTimeFieldType arg0,
            String arg1,
            @Independent @NotModified Locale arg2) { }
        @Modified void saveField(@Independent @NotModified DateTimeFieldType arg0, int arg1) { }
        @UnmodifiableView @Independent(hc = true) @Modified Object saveState() { return null; }
        @Modified void setOffset(@Independent @NotModified Integer arg0) { }
        @Modified void setOffset(int arg0) { }
        @Modified @GetSet("iPivotYear") void setPivotYear(@Independent(absent = true) @NotModified Integer arg0) { }
        @Modified void setZone(@Independent(absent = true) @NotModified DateTimeZone arg0) { }
    }

    //public interface DateTimePrinter
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DateTimePrinter$ {
        @NotModified int estimatePrintedLength() { return 0; }
        @NotModified
        void printTo(
            @Independent @Modified StringBuffer arg0,
            long arg1,
            @Independent(hc = true) @NotModified Chronology arg2,
            int arg3,
            @Independent @NotModified DateTimeZone arg4,
            @Independent @NotModified Locale arg5) { }

        @NotModified
        void printTo(
            @Independent @Modified StringBuffer arg0,
            @Independent(hc = true) @NotModified ReadablePartial arg1,
            @Independent @NotModified Locale arg2) { }

        @NotModified
        void printTo(
            @Independent @Modified Writer arg0,
            long arg1,
            @Independent(hc = true) @NotModified Chronology arg2,
            int arg3,
            @Independent @NotModified DateTimeZone arg4,
            @Independent @NotModified Locale arg5) { }

        @NotModified
        void printTo(
            @Independent @Modified Writer arg0,
            @Independent(hc = true) @NotModified ReadablePartial arg1,
            @Independent @NotModified Locale arg2) { }
    }

    //public class FormatUtils
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- static factories and helpers only (notes-table.md)
    @UtilityClass
    class FormatUtils$ {
        @NotModified static void appendPaddedInteger(@Independent @Modified Appendable arg0, int arg1, int arg2) { }
        @NotModified static void appendPaddedInteger(@Independent @Modified Appendable arg0, long arg1, int arg2) { }
        @NotModified static void appendPaddedInteger(@Independent @Modified StringBuffer arg0, int arg1, int arg2) { }
        @NotModified static void appendPaddedInteger(@Independent @Modified StringBuffer arg0, long arg1, int arg2) { }
        @NotModified static void appendUnpaddedInteger(@Independent @Modified Appendable arg0, int arg1) { }
        @NotModified static void appendUnpaddedInteger(@Independent @Modified Appendable arg0, long arg1) { }
        @NotModified static void appendUnpaddedInteger(@Independent @Modified StringBuffer arg0, int arg1) { }
        @NotModified static void appendUnpaddedInteger(@Independent @Modified StringBuffer arg0, long arg1) { }
        @NotModified static int calculateDigitCount(long arg0) { return 0; }
        @NotModified static void writePaddedInteger(@Independent @Modified Writer arg0, int arg1, int arg2) { }
        @NotModified static void writePaddedInteger(@Independent @Modified Writer arg0, long arg1, int arg2) { }
        @NotModified static void writeUnpaddedInteger(@Independent @Modified Writer arg0, int arg1) { }
        @NotModified static void writeUnpaddedInteger(@Independent @Modified Writer arg0, long arg1) { }
    }

    //public class ISODateTimeFormat
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- static factories and helpers only (notes-table.md)
    @UtilityClass
    class ISODateTimeFormat$ {
        @Independent(absent = true) @NotModified static DateTimeFormatter basicDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicDateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicOrdinalDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicOrdinalDateTime() { return null; }
        @Independent(absent = true) @NotModified
        static DateTimeFormatter basicOrdinalDateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicTTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicTTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicWeekDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicWeekDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter basicWeekDateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter date() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateElementParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateHour() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateHourMinute() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateHourMinuteSecond() { return null; }
        @Independent(absent = true) @NotModified
        static DateTimeFormatter dateHourMinuteSecondFraction() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateHourMinuteSecondMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateOptionalTimeParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter dateTimeParser() { return null; }
        @Independent @NotModified
        static DateTimeFormatter forFields(
            @Independent @Modified Collection<DateTimeFieldType> arg0,
            boolean arg1,
            boolean arg2) { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter hour() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter hourMinute() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter hourMinuteSecond() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter hourMinuteSecondFraction() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter hourMinuteSecondMillis() { return null; }
        @Independent(absent = true) @NotModified
        static DateTimeFormatter localDateOptionalTimeParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter localDateParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter localTimeParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter ordinalDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter ordinalDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter ordinalDateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter tTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter tTimeNoMillis() { return null; }
        @Independent @NotModified static DateTimeFormatter time() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter timeElementParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter timeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter timeParser() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekDate() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekDateTime() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekDateTimeNoMillis() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekyear() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekyearWeek() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter weekyearWeekDay() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter year() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter yearMonth() { return null; }
        @Independent(absent = true) @NotModified static DateTimeFormatter yearMonthDay() { return null; }
    }

    //public class ISOPeriodFormat
    //annotated as EXPECTED; computed mutable @Dependent @Container (1) -- static factories and helpers only (notes-table.md)
    @Container
    @UtilityClass
    class ISOPeriodFormat$ {
        @Independent(absent = true) @NotModified static PeriodFormatter alternate() { return null; }
        @Independent(absent = true) @NotModified static PeriodFormatter alternateExtended() { return null; }
        @Independent(absent = true) @NotModified static PeriodFormatter alternateExtendedWithWeeks() { return null; }
        @Independent(absent = true) @NotModified static PeriodFormatter alternateWithWeeks() { return null; }
        @Independent(absent = true) @NotModified static PeriodFormatter standard() { return null; }
    }

    //public class PeriodFormat
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- static factories and helpers only (notes-table.md)
    @Container
    @UtilityClass
    class PeriodFormat$ {
        @Independent(absent = true) @NotModified static PeriodFormatter getDefault() { return null; }
        @Independent(absent = true) @NotModified static PeriodFormatter wordBased() { return null; }
        @Independent(absent = true) @NotModified
        static PeriodFormatter wordBased(@Independent @NotModified Locale arg0) { return null; }
    }

    //public class PeriodFormatter
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class PeriodFormatter$ {
        PeriodFormatter$(
            @Independent(hc = true) @NotModified PeriodPrinter arg0,
            @Independent(hc = true) @NotModified PeriodParser arg1) { }
        @Independent @NotModified @GetSet("iLocale") Locale getLocale() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iParseType") PeriodType getParseType() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iParser") PeriodParser getParser() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iPrinter") PeriodPrinter getPrinter() { return null; }
        @NotModified boolean isParser() { return false; }
        @NotModified boolean isPrinter() { return false; }
        @NotModified int parseInto(@Independent @Modified ReadWritablePeriod arg0, String arg1, int arg2) { return 0; }
        @Independent @NotModified MutablePeriod parseMutablePeriod(String arg0) { return null; }
        @Independent @NotModified Period parsePeriod(String arg0) { return null; }
        @UnmodifiableView @NotModified String print(@Independent @NotModified ReadablePeriod arg0) { return null; }
        @NotModified
        void printTo(@Independent @Modified StringBuffer arg0, @Independent @NotModified ReadablePeriod arg1) { }

        @NotModified
        void printTo(@Independent @Modified Writer arg0, @Independent @NotModified ReadablePeriod arg1) { }

        @Independent(hc = true) @NotModified
        PeriodFormatter withLocale(@Independent @NotModified Locale arg0) { return null; }

        @Independent(hc = true) @NotModified
        PeriodFormatter withParseType(@Independent @NotModified PeriodType arg0) { return null; }
    }

    //public class PeriodFormatterBuilder
    @Container
    @Independent
    class PeriodFormatterBuilder$ {
        PeriodFormatterBuilder$() { }
        @Fluent @Independent @Modified
        PeriodFormatterBuilder append(@Independent(absent = true) @NotModified PeriodFormatter arg0) { return null; }

        @Fluent @Independent @Modified
        PeriodFormatterBuilder append(
            @Independent(absent = true) @NotModified PeriodPrinter arg0,
            @Independent(absent = true) @NotModified PeriodParser arg1) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendDays() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendHours() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendLiteral(String arg0) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendMillis() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendMillis3Digit() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendMinutes() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendMonths() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendPrefix(String arg0) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendPrefix(String arg0, String arg1) { return null; }
        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendPrefix(
            @Independent @NotModified String[] arg0,
            @Independent @NotModified String[] arg1) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSeconds() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSecondsWithMillis() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSecondsWithOptionalMillis() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSeparator(String arg0) { return null; }
        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendSeparator(String arg0, String arg1) { return null; }

        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendSeparator(String arg0, String arg1, @Independent @NotModified String[] arg2) {
            return null;
        }

        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendSeparatorIfFieldsAfter(String arg0) { return null; }

        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendSeparatorIfFieldsBefore(String arg0) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSuffix(String arg0) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendSuffix(String arg0, String arg1) { return null; }
        @Fluent @Independent @Modified
        PeriodFormatterBuilder appendSuffix(
            @Independent @NotModified String[] arg0,
            @Independent @NotModified String[] arg1) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendWeeks() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder appendYears() { return null; }
        @Modified void clear() { }
        @Fluent @Independent @Modified @GetSet("iMaxParsedDigits")
        PeriodFormatterBuilder maximumParsedDigits(int arg0) { return null; }

        @Fluent @Independent @Modified @GetSet("iMinPrintedDigits")
        PeriodFormatterBuilder minimumPrintedDigits(int arg0) { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder printZeroAlways() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder printZeroIfSupported() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder printZeroNever() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder printZeroRarelyFirst() { return null; }
        @Fluent @Independent @Modified PeriodFormatterBuilder printZeroRarelyLast() { return null; }
        @Fluent @Independent @Modified @GetSet("iRejectSignedValues")
        PeriodFormatterBuilder rejectSignedValues(boolean arg0) { return null; }
        @Independent @Modified PeriodFormatter toFormatter() { return null; }
        @Independent @Modified PeriodParser toParser() { return null; }
        @Independent @Modified PeriodPrinter toPrinter() { return null; }
    }

    //public interface PeriodParser
    //annotated as EXPECTED; computed @FinalFields @Independent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class PeriodParser$ {
        @NotModified
        int parseInto(
            @Independent @Modified ReadWritablePeriod arg0,
            String arg1,
            int arg2,
            @Independent @NotModified Locale arg3) { return 0; }
    }

    //public interface PeriodPrinter
    //annotated as EXPECTED; computed @FinalFields @Independent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class PeriodPrinter$ {
        @NotModified
        int calculatePrintedLength(@Independent @NotModified ReadablePeriod arg0, @Independent @NotModified Locale arg1) {
            return 0;
        }

        @NotModified
        int countFieldsToPrint(
            @Independent @NotModified ReadablePeriod arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return 0; }

        @NotModified
        void printTo(
            @Independent @Modified StringBuffer arg0,
            @Independent @NotModified ReadablePeriod arg1,
            @Independent @NotModified Locale arg2) { }

        @NotModified
        void printTo(
            @Independent @Modified Writer arg0,
            @Independent @NotModified ReadablePeriod arg1,
            @Independent @NotModified Locale arg2) { }
    }
}
