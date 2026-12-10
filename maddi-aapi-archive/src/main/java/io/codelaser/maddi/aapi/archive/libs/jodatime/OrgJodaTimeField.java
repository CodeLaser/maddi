package io.codelaser.maddi.aapi.archive.libs.jodatime;
import java.math.RoundingMode;
import java.util.Locale;
import org.joda.time.*;
import org.joda.time.field.*;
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
public class OrgJodaTimeField {
    public static final String PACKAGE_NAME = "org.joda.time.field";
    //public abstract class AbstractPartialFieldProperty
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractPartialFieldProperty$ {
        @NotModified int compareTo(@Independent @NotModified ReadableInstant arg0) { return 0; }
        @NotModified int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @NotModified int get() { return 0; }
        @UnmodifiableView @NotModified String getAsShortText() { return null; }
        @UnmodifiableView @NotModified String getAsShortText(@Independent @NotModified Locale arg0) { return null; }
        @UnmodifiableView @NotModified String getAsString() { return null; }
        @UnmodifiableView @NotModified String getAsText() { return null; }
        @UnmodifiableView @NotModified String getAsText(@Independent @NotModified Locale arg0) { return null; }
        @Independent @NotModified DurationField getDurationField() { return null; }
        @Independent @NotModified DateTimeField getField() { return null; }
        @UnmodifiableView @Independent @NotModified DateTimeFieldType getFieldType() { return null; }
        @NotModified int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumValue() { return 0; }
        @NotModified int getMaximumValueOverall() { return 0; }
        @NotModified int getMinimumValue() { return 0; }
        @NotModified int getMinimumValueOverall() { return 0; }
        @UnmodifiableView @NotModified String getName() { return null; }
        @Independent @NotModified DurationField getRangeDurationField() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class AbstractReadableInstantFieldProperty implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- implemented by mutable and immutable classes alike; declares no field; no method modifies an argument (notes-table.md)
    @FinalFields
    @Container
    @Independent(absent = true)
    class AbstractReadableInstantFieldProperty$ {
        AbstractReadableInstantFieldProperty$() { }
        @NotModified int compareTo(@Independent @NotModified ReadableInstant arg0) { return 0; }
        @NotModified int compareTo(@Independent @NotModified ReadablePartial arg0) { return 0; }
        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }
        @NotModified int get() { return 0; }
        @UnmodifiableView @NotModified String getAsShortText() { return null; }
        @UnmodifiableView @NotModified String getAsShortText(@Independent @NotModified Locale arg0) { return null; }
        @UnmodifiableView @NotModified String getAsString() { return null; }
        @UnmodifiableView @NotModified String getAsText() { return null; }
        @UnmodifiableView @NotModified String getAsText(@Independent @NotModified Locale arg0) { return null; }
        @NotModified int getDifference(@Independent @NotModified ReadableInstant arg0) { return 0; }
        @NotModified long getDifferenceAsLong(@Independent @NotModified ReadableInstant arg0) { return 0L; }
        @Independent @NotModified DurationField getDurationField() { return null; }
        @Independent(absent = true) @NotModified DateTimeField getField() { return null; }
        @UnmodifiableView @Independent @NotModified DateTimeFieldType getFieldType() { return null; }
        @NotModified int getLeapAmount() { return 0; }
        @Independent @NotModified DurationField getLeapDurationField() { return null; }
        @NotModified int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }
        @NotModified int getMaximumValue() { return 0; }
        @NotModified int getMaximumValueOverall() { return 0; }
        @NotModified int getMinimumValue() { return 0; }
        @NotModified int getMinimumValueOverall() { return 0; }
        @UnmodifiableView @NotModified String getName() { return null; }
        @Independent @NotModified DurationField getRangeDurationField() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
        @NotModified boolean isLeap() { return false; }
        @NotModified long remainder() { return 0L; }
        @Independent @NotModified Interval toInterval() { return null; }
        //override from java.lang.Object
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class BaseDateTimeField extends DateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class BaseDateTimeField$ {
        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] add(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified

        int[] addWrapField(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] addWrapPartial(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsShortText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsShortText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getLeapAmount(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getLeapDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMaximumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMinimumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DateTimeFieldType getType() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLeap(long arg0) { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isSupported() { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1, @Independent @NotModified Locale arg2) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            String arg3,
            @Independent @NotModified Locale arg4) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }

        //override from java.lang.Object, org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class BaseDurationField extends DurationField implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Independent(hc = true) @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class BaseDurationField$ {
        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified DurationField arg0) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DurationField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DurationFieldType getType() { return null; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isSupported() { return false; }

        //override from java.lang.Object, org.joda.time.DurationField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public abstract class DecoratedDateTimeField extends BaseDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DecoratedDateTimeField$ {
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getRangeDurationField() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iField") DateTimeField getWrappedField() { return null; }
        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class DecoratedDurationField extends BaseDurationField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DecoratedDurationField$ {
        DecoratedDurationField$(
            @Independent(hc = true) @NotModified DurationField arg0,
            @Independent(hc = true) @NotModified DurationFieldType arg1) { }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }
        @Independent(hc = true) @NotModified @GetSet("iField") DurationField getWrappedField() { return null; }
        //override from org.joda.time.DurationField
        @NotModified
        boolean isPrecise() { return false; }
    }

    //public class DelegatedDateTimeField extends DateTimeField implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DelegatedDateTimeField$ {
        DelegatedDateTimeField$(@Independent(hc = true) @NotModified DateTimeField arg0) { }
        DelegatedDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1) { }

        DelegatedDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DateTimeFieldType arg2) { }

        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] add(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified

        int[] addWrapField(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] addWrapPartial(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsShortText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsShortText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsShortText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getAsText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified

        String getAsText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getLeapAmount(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getLeapDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMaximumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMinimumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DateTimeFieldType getType() { return null; }
        @Independent(hc = true) @NotModified @GetSet("iField") DateTimeField getWrappedField() { return null; }
        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLeap(long arg0) { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isSupported() { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1, @Independent @NotModified Locale arg2) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            String arg3,
            @Independent @NotModified Locale arg4) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(@Independent @NotModified ReadablePartial arg0, int arg1, @Independent(dependentReturnValue = true) @Modified int[] arg2, int arg3) {
            return null;
        }

        //override from java.lang.Object, org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class DelegatedDurationField extends DurationField implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class DelegatedDurationField$ {
        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified DurationField arg0) { return 0; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DurationField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DurationFieldType getType() { return null; }

        //override from org.joda.time.DurationField
        @NotModified
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }
        @Independent(hc = true) @NotModified @GetSet("iField") DurationField getWrappedField() { return null; }
        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isPrecise() { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isSupported() { return false; }

        //override from java.lang.Object, org.joda.time.DurationField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class DividedDateTimeField extends DecoratedDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class DividedDateTimeField$ {
        DividedDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1,
            int arg2) { }

        DividedDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DateTimeFieldType arg2,
            int arg3) { }

        DividedDateTimeField$(
            @Independent(hc = true) @NotModified RemainderDateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1) { }

        DividedDateTimeField$(
            @Independent(hc = true) @NotModified RemainderDateTimeField arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DateTimeFieldType arg2) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }
        @NotModified @GetSet("iDivisor") int getDivisor() { return 0; }
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iDurationField")
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified @GetSet("iMax")
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified @GetSet("iMin")
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class FieldUtils
    //annotated as EXPECTED; computed @Immutable(hc = true) (1) -- static factories and helpers only (notes-table.md)
    @Container
    @UtilityClass
    class FieldUtils$ {
        @NotModified
        static boolean equals(@Independent @NotModified Object arg0, @Independent @NotModified Object arg1) {
            return false;
        }
        @NotModified static int getWrappedValue(int arg0, int arg1, int arg2) { return 0; }
        @NotModified static int getWrappedValue(int arg0, int arg1, int arg2, int arg3) { return 0; }
        @NotModified static int safeAdd(int arg0, int arg1) { return 0; }
        @NotModified static long safeAdd(long arg0, long arg1) { return 0L; }
        @NotModified static long safeDivide(long arg0, long arg1) { return 0L; }
        @NotModified
        static long safeDivide(long arg0, long arg1, @Independent @NotModified RoundingMode arg2) { return 0L; }
        @NotModified static int safeMultiply(int arg0, int arg1) { return 0; }
        @NotModified static long safeMultiply(long arg0, int arg1) { return 0L; }
        @NotModified static long safeMultiply(long arg0, long arg1) { return 0L; }
        @NotModified static int safeMultiplyToInt(long arg0, long arg1) { return 0; }
        @NotModified static int safeNegate(int arg0) { return 0; }
        @NotModified static long safeSubtract(long arg0, long arg1) { return 0L; }
        @NotModified static int safeToInt(long arg0) { return 0; }
        @NotModified static void verifyValueBounds(String arg0, int arg1, int arg2, int arg3) { }
        @NotModified
        static void verifyValueBounds(@Independent @NotModified DateTimeField arg0, int arg1, int arg2, int arg3) { }

        @NotModified
        static void verifyValueBounds(@Independent @NotModified DateTimeFieldType arg0, int arg1, int arg2, int arg3) { }
    }

    //public abstract class ImpreciseDateTimeField extends BaseDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class ImpreciseDateTimeField$ {
        ImpreciseDateTimeField$(@Independent(hc = true) @NotModified DateTimeFieldType arg0, long arg1) { }
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iDurationField")
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class LenientDateTimeField extends DelegatedDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class LenientDateTimeField$ {
        @Independent @NotModified
        static DateTimeField getInstance(
            @Independent @NotModified DateTimeField arg0,
            @Independent @NotModified Chronology arg1) { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public final class MillisDurationField extends DurationField implements Serializable
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class MillisDurationField$ {
        @Independent(absent = true) @NotModified static final DurationField INSTANCE = null;
        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified DurationField arg0) { return 0; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getMillis(int arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getMillis(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DurationField
        @UnmodifiableView @Independent @NotModified
        DurationFieldType getType() { return null; }

        //override from org.joda.time.DurationField
        @NotModified
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getValueAsLong(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @Identity @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isPrecise() { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isSupported() { return false; }

        //override from java.lang.Object, org.joda.time.DurationField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public class OffsetDateTimeField extends DecoratedDateTimeField
    //annotated as EXPECTED; computed @FinalFields (eventual) @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class OffsetDateTimeField$ {
        OffsetDateTimeField$(@Independent(hc = true) @NotModified DateTimeField arg0, int arg1) { }
        OffsetDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1,
            int arg2) { }

        OffsetDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1,
            int arg2,
            int arg3,
            int arg4) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Identity @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Identity @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getLeapAmount(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getLeapDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified @GetSet("iMax")
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified @GetSet("iMin")
        int getMinimumValue() { return 0; }
        @NotModified @GetSet("iOffset") int getOffset() { return 0; }
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        boolean isLeap(long arg0) { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class PreciseDateTimeField extends PreciseDurationDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class PreciseDateTimeField$ {
        PreciseDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DurationField arg2) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMaximumValue() { return 0; }
        @NotModified @GetSet("iRange") int getRange() { return 0; }
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iRangeField")
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.PreciseDurationDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public abstract class PreciseDurationDateTimeField extends BaseDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class PreciseDurationDateTimeField$ {
        PreciseDurationDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified DurationField arg1) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iUnitField")
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMinimumValue() { return 0; }
        @NotModified @GetSet("iUnitMillis") long getUnitMillis() { return 0L; }
        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class PreciseDurationField extends BaseDurationField
    //annotated as EXPECTED; computed @FinalFields (eventual) @Independent(hc = true) @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class PreciseDurationField$ {
        PreciseDurationField$(@Independent(hc = true) @NotModified DurationFieldType arg0, long arg1) { }
        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified @GetSet("iUnitMillis")
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isPrecise() { return false; }
    }

    //public class RemainderDateTimeField extends DecoratedDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent @Container (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class RemainderDateTimeField$ {
        RemainderDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1,
            int arg2) { }

        RemainderDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DateTimeFieldType arg2,
            int arg3) { }
        RemainderDateTimeField$(@Independent(hc = true) @NotModified DividedDateTimeField arg0) { }
        RemainderDateTimeField$(
            @Independent(hc = true) @NotModified DividedDateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1) { }

        RemainderDateTimeField$(
            @Independent(hc = true) @NotModified DividedDateTimeField arg0,
            @Independent(hc = true) @NotModified DurationField arg1,
            @Independent(hc = true) @NotModified DateTimeFieldType arg2) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }
        @NotModified @GetSet("iDivisor") int getDivisor() { return 0; }
        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iDurationField")
        DurationField getDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @Independent(hc = true) @NotModified @GetSet("iRangeField")
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class ScaledDurationField extends DecoratedDurationField
    //annotated as EXPECTED; computed @FinalFields (eventual) @Dependent @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class ScaledDurationField$ {
        ScaledDurationField$(
            @Independent(hc = true) @NotModified DurationField arg0,
            @Independent(hc = true) @NotModified DurationFieldType arg1,
            int arg2) { }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        long getMillis(int arg0) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        long getMillis(long arg0) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }
        @NotModified @GetSet("iScalar") int getScalar() { return 0; }
        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        int getValue(long arg0) { return 0; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        int getValue(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField, org.joda.time.field.BaseDurationField
        @NotModified
        long getValueAsLong(long arg0) { return 0L; }

        //override from org.joda.time.DurationField, org.joda.time.field.DecoratedDurationField
        @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }
    }

    //public final class SkipDateTimeField extends DelegatedDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class SkipDateTimeField$ {
        SkipDateTimeField$(
            @Independent(hc = true) @NotModified Chronology arg0,
            @Independent(hc = true) @NotModified DateTimeField arg1) { }

        SkipDateTimeField$(
            @Independent(hc = true) @NotModified Chronology arg0,
            @Independent(hc = true) @NotModified DateTimeField arg1,
            int arg2) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified @GetSet("iMinValue")
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public final class SkipUndoDateTimeField extends DelegatedDateTimeField
    //annotated as EXPECTED; computed @FinalFields @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class SkipUndoDateTimeField$ {
        SkipUndoDateTimeField$(
            @Independent(hc = true) @NotModified Chronology arg0,
            @Independent(hc = true) @NotModified DateTimeField arg1) { }

        SkipUndoDateTimeField$(
            @Independent(hc = true) @NotModified Chronology arg0,
            @Independent(hc = true) @NotModified DateTimeField arg1,
            int arg2) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified @GetSet("iMinValue")
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public class StrictDateTimeField extends DelegatedDateTimeField
    //annotated as EXPECTED; computed @FinalFields (eventual) @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class StrictDateTimeField$ {
        @Independent @NotModified
        static DateTimeField getInstance(@Independent @NotModified DateTimeField arg0) { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.DelegatedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }

    //public final class UnsupportedDateTimeField extends DateTimeField implements Serializable
    //annotated as EXPECTED; computed mutable @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class UnsupportedDateTimeField$ {
        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] add(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @NotModified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] addWrapField(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @NotModified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] addWrapPartial(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @NotModified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsShortText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsShortText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsShortText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified

        String getAsShortText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified

        String getAsShortText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsText(int arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsText(long arg0) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        String getAsText(long arg0, @Independent @NotModified Locale arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified

        String getAsText(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent @NotModified Locale arg2) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified

        String getAsText(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified Locale arg1) {
            return null;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified @GetSet("iDurationField")
        DurationField getDurationField() { return null; }

        @Independent(hc = true) @NotModified
        static UnsupportedDateTimeField getInstance(
            @Independent(hc = true) @NotModified DateTimeFieldType arg0,
            @Independent(hc = true) @NotModified DurationField arg1) { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getLeapAmount(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified
        DurationField getLeapDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumShortTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumTextLength(@Independent @NotModified Locale arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMaximumValue(@Independent @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMaximumValue(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified int[] arg1) {
            return 0;
        }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified
        int getMinimumValue(@Independent @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField
        @NotModified

        int getMinimumValue(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified int[] arg1) {
            return 0;
        }

        //override from org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified
        DurationField getRangeDurationField() { return null; }

        //override from org.joda.time.DateTimeField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DateTimeFieldType getType() { return null; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLeap(long arg0) { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isLenient() { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        boolean isSupported() { return false; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, String arg1, @Independent @NotModified Locale arg2) { return 0L; }

        //override from org.joda.time.DateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @NotModified int[] arg2,
            String arg3,
            @Independent @NotModified Locale arg4) { return null; }

        //override from org.joda.time.DateTimeField
        @Independent @NotModified

        int[] set(
            @Independent @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @NotModified int[] arg2,
            int arg3) { return null; }

        //override from java.lang.Object, org.joda.time.DateTimeField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public final class UnsupportedDurationField extends DurationField implements Serializable
    //annotated as EXPECTED; computed mutable @Dependent @Container (1) -- immutable: every operation returns a new object; no method modifies an argument (notes-table.md)
    @ImmutableContainer(hc = true)
    class UnsupportedDurationField$ {
        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from java.lang.Comparable
        @NotModified
        int compareTo(@Independent @NotModified DurationField arg0) { return 0; }

        //override from java.lang.Object
        @NotModified
        public boolean equals(@Independent @NotModified Object arg0) { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        @Independent(hc = true) @NotModified
        static UnsupportedDurationField getInstance(@Independent(hc = true) @NotModified DurationFieldType arg0) {
            return null;
        }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(int arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getMillis(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DurationField
        @UnmodifiableView @NotModified
        String getName() { return null; }

        //override from org.joda.time.DurationField
        @Independent(hc = true) @NotModified @GetSet("iType")
        DurationFieldType getType() { return null; }

        //override from org.joda.time.DurationField
        @NotModified
        long getUnitMillis() { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        int getValue(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0) { return 0L; }

        //override from org.joda.time.DurationField
        @NotModified
        long getValueAsLong(long arg0, long arg1) { return 0L; }

        //override from java.lang.Object
        @NotModified
        public int hashCode() { return 0; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isPrecise() { return false; }

        //override from org.joda.time.DurationField
        @NotModified
        boolean isSupported() { return false; }

        //override from java.lang.Object, org.joda.time.DurationField
        @UnmodifiableView @NotModified
        public String toString() { return null; }
    }

    //public final class ZeroIsMaxDateTimeField extends DecoratedDateTimeField
    //annotated as EXPECTED; computed @FinalFields (eventual) @Dependent (1) -- immutable; a method writes into an argument (an int[], a buffer, a target) (notes-table.md)
    @Immutable(hc = true)
    class ZeroIsMaxDateTimeField$ {
        ZeroIsMaxDateTimeField$(
            @Independent(hc = true) @NotModified DateTimeField arg0,
            @Independent(hc = true) @NotModified DateTimeFieldType arg1) { }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long add(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long addWrapField(long arg0, int arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified

        int[] addWrapField(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            int arg1,
            @Independent(dependentReturnValue = true) @Modified int[] arg2,
            int arg3) { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int get(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getDifference(long arg0, long arg1) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long getDifferenceAsLong(long arg0, long arg1) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getLeapAmount(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @Independent(hc = true) @NotModified
        DurationField getLeapDurationField() { return null; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int getMaximumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMaximumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMaximumValue(@Independent(hc = true) @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified

        int getMaximumValue(
            @Independent(hc = true) @NotModified ReadablePartial arg0,
            @Independent(hc = true) @NotModified int[] arg1) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        int getMinimumValue() { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMinimumValue(long arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        int getMinimumValue(@Independent @NotModified ReadablePartial arg0) { return 0; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified

        int getMinimumValue(@Independent @NotModified ReadablePartial arg0, @Independent @NotModified int[] arg1) {
            return 0;
        }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        boolean isLeap(long arg0) { return false; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long remainder(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long roundFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfCeiling(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfEven(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField
        @NotModified
        long roundHalfFloor(long arg0) { return 0L; }

        //override from org.joda.time.DateTimeField, org.joda.time.field.BaseDateTimeField, org.joda.time.field.DecoratedDateTimeField
        @NotModified
        long set(long arg0, int arg1) { return 0L; }
    }
}
