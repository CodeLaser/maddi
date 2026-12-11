#!/usr/bin/env python3
"""
The correction table of JODATIME.md: where the hints for joda-time state something other than what maddi computes
from joda-time's source, and why. ComposeAnalysisHints.applyExpected reads the rows (`| pattern | computed |
expected | gap |`) and overwrites maddi's verdicts with the expected ones before it prints the hints.

Every correction below was checked against joda-time 2.15.0's source; the hints that result were checked against
what joda-time's own test suites write when they run (JODATIME.md, "How the hints were checked").

Rows, in the order applyExpected reads them:
  - TYPE rows, the first matching one wins. `@ImmutableContainer(hc = true)`: an immutable class none of whose
    methods modifies an argument.
    `@Immutable(hc = true)`: an immutable class with a method that writes into an argument (a DateTimeField's
    set/add write into their int[] values, a formatter's printTo into its buffer, parseInto into its target).
    `@UtilityClass`: static factories only. `@Container`: no method modifies an argument, no immutability claim.
    hc ("hidden content"): each holds an abstract Chronology, DateTimeZone, DateTimeField or formatter part that code
    outside the library may implement.
    Checked: outside the Mutable* classes and the ReadWritable* interfaces, a field of joda-time is written after
    construction only in readObject, in AssembledChronology.setFields (called from the constructor and readObject),
    or into a cache: a field holding a value computed from other state, filled on first use (a table of years, of
    zone offsets, a hash code, a formatter, a chronology per zone). A caller cannot tell whether a cache was filled,
    so filling one is not a modification; maddi computes it as one, which the MEMBER rows below correct.
  - MEMBER rows `type#method` and `type#*`: the receiver of a method of a class that is not immutable, a static
    method, or a method's global effect (@StaticSideEffects).
  - PARAMETER rows `type#method(ParamType)`: every parameter of that type in the matching methods.
    Checked: no method of joda-time casts a parameter of a read-only type to a writable one; the only casts to
    ReadWritable* are of `this`, in constructors.

USAGE
    python3 jodatime-expected-table.py <analysis-results-dir>
        a SOURCE run of joda-time (TestJodaTime, JODA_RESULTS_DIR); used only for the "computed" column.
"""
import importlib.util
import os
import sys

_spec = importlib.util.spec_from_file_location('guava_table', os.path.join(os.path.dirname(__file__),
                                                                         'guava-expected-table.py'))
_guava = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(_guava)
load, members, summarise = _guava.load, _guava.members, _guava.summarise

P = 'org.joda.time.'
VALUE = '@ImmutableContainer(hc = true)'
IMMUTABLE = '@Immutable(hc = true)'
UTILITY = '@UtilityClass'

CACHED_FACTORY = 'a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified'
CACHED_FACTORIES = [
    'chrono.' + c + 'Chronology#getInstance' for c in (
        'Buddhist', 'Coptic', 'Ethiopic', 'GJ', 'Gregorian', 'ISO', 'Islamic', 'Julian')] + [
    'chrono.GJChronology#getInstanceUTC', 'field.UnsupportedDateTimeField#getInstance',
    'field.UnsupportedDurationField#getInstance'] + [
    'PeriodType#' + m for m in (
        'standard', 'yearMonthDayTime', 'yearMonthDay', 'yearWeekDayTime', 'yearWeekDay', 'yearDayTime', 'yearDay',
        'dayTime', 'time', 'years', 'months', 'weeks', 'days', 'hours', 'minutes', 'seconds', 'millis',
        'forFields')] + [
    'format.DateTimeFormat#' + m for m in (
        'forPattern', 'forStyle', 'patternForStyle', 'shortDate', 'shortTime', 'shortDateTime', 'mediumDate',
        'mediumTime', 'mediumDateTime', 'longDate', 'longTime', 'longDateTime', 'fullDate', 'fullTime',
        'fullDateTime')] + [
    'format.ISOPeriodFormat#' + m for m in (
        'standard', 'alternate', 'alternateExtended', 'alternateWithWeeks', 'alternateExtendedWithWeeks')] + [
    'format.PeriodFormat#getDefault', 'format.PeriodFormat#wordBased']
WITH_PROPERTY = ['DateMidnight', 'DateTime', 'LocalDate', 'LocalDateTime', 'LocalTime', 'MonthDay', 'Partial',
                 'TimeOfDay', 'YearMonth', 'YearMonthDay']
VALUES = WITH_PROPERTY + [t + '.Property' for t in WITH_PROPERTY] + [
    'Instant', 'Duration', 'Period', 'Interval', 'Years', 'Months', 'Weeks', 'Days', 'Hours', 'Minutes', 'Seconds',
    'PeriodType', 'DateTimeFieldType', 'DurationFieldType', 'DateTimeComparator',
    'DateTimeZone', 'tz.CachedDateTimeZone', 'tz.FixedDateTimeZone',
    'Chronology', 'chrono.*',
    'DurationField', 'field.BaseDurationField', 'field.DecoratedDurationField', 'field.DelegatedDurationField',
    'field.MillisDurationField', 'field.PreciseDurationField', 'field.ScaledDurationField',
    'field.UnsupportedDurationField',
]
# every DateTimeField: set/add/addWrapField/addWrapPartial write into their int[] values argument
# the printer and parser interfaces: their javadoc claims nothing, but joda-time's formatters, documented as
# immutable ("instances of this class are immutable"), hold them; every implementation in joda-time is finished
# while its builder builds it
IMMUTABLES = ['DateTimeField', 'format.DateTimePrinter', 'format.DateTimeParser', 'format.PeriodPrinter',
              'format.PeriodParser'] + ['field.' + f for f in (
    'BaseDateTimeField', 'DecoratedDateTimeField', 'DelegatedDateTimeField', 'DividedDateTimeField',
    'ImpreciseDateTimeField', 'LenientDateTimeField', 'OffsetDateTimeField', 'PreciseDateTimeField',
    'PreciseDurationDateTimeField', 'RemainderDateTimeField', 'SkipDateTimeField', 'SkipUndoDateTimeField',
    'StrictDateTimeField', 'UnsupportedDateTimeField', 'ZeroIsMaxDateTimeField')] + [
    'format.DateTimeFormatter', 'format.PeriodFormatter']
# no immutability claim; no method modifies an argument. The interfaces and abstract classes shared by the mutable and
# immutable classes declare no field; the three Mutable* classes change only themselves
SHARED = ['ReadableInstant', 'ReadableDateTime', 'ReadablePartial', 'ReadableDuration', 'ReadablePeriod',
          'ReadableInterval', 'base.AbstractInstant', 'base.AbstractDateTime', 'base.AbstractDuration',
          'base.AbstractInterval', 'base.AbstractPartial', 'base.AbstractPeriod',
          'field.AbstractReadableInstantFieldProperty', 'field.AbstractPartialFieldProperty']
MUTABLE_CONTAINERS = ['MutableDateTime', 'MutableInterval', 'MutablePeriod']
UTILITIES = ['field.FieldUtils', 'format.DateTimeFormat', 'format.ISODateTimeFormat', 'format.ISOPeriodFormat',
             'format.PeriodFormat', 'format.FormatUtils']

QUERY = 'every method it declares is a query: it returns a value or a new object and changes nothing'
# interfaces and abstract classes implemented by mutable and immutable classes alike: no immutability claim, but
# every method they declare is a query; lookups whose implementations fill a cache no caller can observe
QUERY_TYPES = ['ReadableInstant', 'ReadableDateTime', 'ReadablePartial', 'ReadableDuration', 'ReadablePeriod',
               'ReadableInterval', 'base.AbstractInstant', 'base.AbstractDateTime', 'base.AbstractDuration',
               'base.AbstractInterval', 'base.AbstractPartial', 'base.AbstractPeriod',
               'field.AbstractReadableInstantFieldProperty', 'field.AbstractPartialFieldProperty',
               'DateTimeUtils.MillisProvider', 'tz.Provider', 'tz.NameProvider', 'tz.DefaultNameProvider',
               'tz.ZoneInfoProvider', 'tz.UTCProvider',
               'format.DateTimePrinter', 'format.DateTimeParser', 'format.PeriodPrinter', 'format.PeriodParser',
               'convert.Converter', 'convert.InstantConverter', 'convert.PartialConverter',
               'convert.DurationConverter', 'convert.PeriodConverter', 'convert.IntervalConverter',
               'convert.AbstractConverter']

PROPERTY = 'returns a Property over the receiver, changes nothing (the Property\'s set/add methods do)'
GLOBAL = 'changes joda-time\'s global configuration'
LAZY = ('no @StaticSideEffects: the only global state these methods write is DateTimeZone\'s default zone, provider '
        'and name provider, each filled on first use and never changed except by the setters above')
# (pattern, expected, gap); the first row stating a modification decides it, the first stating @StaticSideEffects
MEMBER_ROWS = [
    ('DateTimeZone#setDefault', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeZone#setProvider', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeZone#setNameProvider', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeUtils#setCurrentMillisSystem', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeUtils#setCurrentMillisFixed', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeUtils#setCurrentMillisOffset', '@Modified @StaticSideEffects', GLOBAL),
    ('DateTimeUtils#setCurrentMillisProvider', '@Modified @StaticSideEffects', GLOBAL),
    # cZoneNames is filled on first use (a cache, so the source run marks it @IgnoreModifications) and replaced here
    ('DateTimeUtils#setDefaultTimeZoneNames', '@Modified @StaticSideEffects', GLOBAL),
    ('tz.ZoneInfoLogger#set', '@Modified @StaticSideEffects', 'sets the logger\'s per-thread verbose flag'),
    ('tz.ZoneInfoCompiler#main', '@Modified @StaticSideEffects', 'compiles zone files, writes files and the logger'),
    # the static lookups of DateTimeZone fill their globals on first use only
    ('DateTimeZone#getDefault', '@NotModified', 'fills the default zone on first use, a cache'),
    ('DateTimeZone#getProvider', '@NotModified', 'fills the provider on first use, a cache'),
    ('DateTimeZone#getNameProvider', '@NotModified', 'fills the name provider on first use, a cache'),
    ('DateTimeZone#getAvailableIDs', '@NotModified', 'a query through the provider, filled on first use'),
    ('DateTimeZone#forID', '@NotModified', 'a lookup through the provider, filled on first use'),
    ('DateTimeZone#forTimeZone', '@NotModified', 'a lookup through the provider, filled on first use'),
    ('DateTimeZone#forOffsetHours', '@NotModified', 'a factory'),
    ('DateTimeZone#forOffsetHoursMinutes', '@NotModified', 'a factory'),
    ('DateTimeZone#forOffsetMillis', '@NotModified', 'a factory'),
    ('DateTimeUtils#getDefaultTimeZoneNames', '@NotModified', 'fills the default names on first use, a cache'),
] + [(t + '#parse' + t, '@NotModified', 'parses with a static final formatter built when the class loads; a formatter '
      'is immutable') for t in ('Years', 'Months', 'Weeks', 'Days', 'Hours', 'Minutes', 'Seconds')] + [
    # static factories that look their result up in a cache of the class, and add it when it is missing; a caller
    # cannot tell the difference, so they do not modify anything (maddi: modifying, the cache is static state of the
    # class)
] + [(f, '@NotModified', CACHED_FACTORY) for f in CACHED_FACTORIES] + [
    # MutableDateTime: the property accessors and copies are queries; set*/add* are the mutators
] + [('MutableDateTime#' + m, '@NotModified', PROPERTY) for m in (
    'era', 'centuryOfEra', 'yearOfCentury', 'yearOfEra', 'year', 'weekyearOfCentury', 'weekyear', 'monthOfYear',
    'weekOfWeekyear', 'dayOfYear', 'dayOfMonth', 'dayOfWeek', 'hourOfDay', 'minuteOfDay', 'minuteOfHour',
    'secondOfDay', 'secondOfMinute', 'millisOfDay', 'millisOfSecond', 'property')] + [
    ('base.BasePartial#toString', '@NotModified', 'formats the partial, changes nothing'),
] + [(t + '#*', '@NotModified', QUERY) for t in QUERY_TYPES] + [
    ('*#*', 'no @StaticSideEffects', LAZY),
]

READ_ONLY = ['ReadableInstant', 'ReadableDateTime', 'ReadablePartial', 'ReadableDuration', 'ReadablePeriod',
             'ReadableInterval', 'Chronology', 'DateTimeZone', 'DateTimeField', 'DurationField', 'DateTimeFieldType',
             'DurationFieldType', 'PeriodType', 'format.DateTimeFormatter', 'format.PeriodFormatter',
             'format.DateTimePrinter', 'format.DateTimeParser', 'format.PeriodPrinter', 'format.PeriodParser',
             'tz.Provider', 'tz.NameProvider', 'DateTimeUtils.MillisProvider'] + [
    v for v in VALUES if '*' not in v and not v.startswith(('tz.', 'field.')) and not v.endswith('.Property')
    and v not in ('DateTimeComparator', 'DurationField', 'Chronology', 'DateTimeZone', 'DateTimeFieldType',
                  'DurationFieldType', 'PeriodType')]
PARAMETER_ROWS = [('*#*(' + P + t + ')', '@NotModified',
                   'read-only: no method of joda-time modifies a ' + t.split('.')[-1]) for t in READ_ONLY] + [
    ('*#equals(java.lang.Object)', '@NotModified', 'compares, reading the other object; at most it fills a cache'),
    ('format.DateTimeFormatterBuilder#append(' + P + 'format.DateTimeParser[])', '@NotModified',
     'copies the parsers out of the array, never writes it'),
    ('*#getMaximumValue(int[])', '@NotModified', 'reads the values of the partial, writes none'),
    ('*#getMinimumValue(int[])', '@NotModified', 'reads the values of the partial, writes none'),
    ('*#validate(int[])', '@NotModified', 'checks the values of the partial, writes none'),
    ('convert.*#getPartialValues(java.lang.Object)', '@NotModified',
     'reads the object it converts (a Calendar through getTime(), which the JDK hints call @NotModified)'),
    ('format.DateTimeFormatterBuilder#appendTimeZoneName(java.util.Map)', '@NotModified',
     'stores the map and only reads it, when parsing'),
    ('format.DateTimeFormatterBuilder#appendTimeZoneShortName(java.util.Map)', '@NotModified',
     'stores the map and only reads it, when parsing'),
    ('LocalDate#fromDateFields(java.util.Date)', '@NotModified',
     'reads the date; the computed @Modified comes from the JDK hints, which leave Date.getTime() unannotated'),
    ('LocalDateTime#fromDateFields(java.util.Date)', '@NotModified',
     'reads the date; the computed @Modified comes from the JDK hints, which leave Date.getTime() unannotated'),
    ('LocalDateTime#toDate(java.util.TimeZone)', '@NotModified',
     'hands the zone to Calendar.getInstance, which does not modify it'),
]


def full(pattern):
    """`DateTime#plus` -> `org.joda.time.DateTime#plus`; `*#...` -> `org.joda.time.*#...`."""
    return P + pattern if not pattern.startswith('*') else P + pattern


def main():
    types = load(sys.argv[1])
    print('| pattern | computed | expected | gap |')
    print('|---|---|---|---|')
    # before chrono.*: the one mutable class of the package, filled by AssembledChronology's assemble methods
    print(f'| `{P}chrono.AssembledChronology.Fields` | see the hint | no immutability claim | '
          f'mutable: assemble and copyFieldsFrom fill it while a chronology is built |')
    for kind, names, gap in (
            (VALUE, VALUES, 'immutable: every operation returns a new object; no method modifies an argument'),
            (IMMUTABLE, IMMUTABLES, 'immutable; a method writes into an argument (an int[], a buffer, a target)'),
            (UTILITY, UTILITIES, 'static factories and helpers only'),
            ('@FinalFields @Container', SHARED, 'implemented by mutable and immutable classes alike; declares no '
             'field; no method modifies an argument'),
            ('@Container', MUTABLE_CONTAINERS, 'mutable; no method modifies an argument, only the receiver')):
        for n in names:
            pattern = P + n
            matched = [t for t in types if (t.startswith(pattern[:-1]) if pattern.endswith('*') else t == pattern)]
            computed = summarise(types, matched) if matched else 'not in the run'
            print(f'| `{pattern}` | {computed} | {kind} | {gap} |')
    for pattern, expected, gap in MEMBER_ROWS + PARAMETER_ROWS:
        print(f'| `{full(pattern)}` | see the hint | {expected} | {gap} |')


if __name__ == '__main__':
    main()
