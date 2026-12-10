# joda-time 1.6 and 2.15.0: analysis hints

Status: 2026-12-10. Covers the hint files next to this report and their compiled results in
`src/main/resources/.../analyzedPackageFiles/libs/jodatime`, which are packed into `libs.jar`: every maddi run loads
them. One set of hints, composed from 2.15.0, serves both versions.

## What the hints state

joda-time's own documentation says it: the date-times, partials, periods, durations, intervals, chronologies,
fields, time zones and formatters are immutable, and every `plusX`, `minusX` and `withX` returns a new object. Only
`MutableDateTime`, `MutableInterval`, `MutablePeriod`, the two formatter builders, the parser bucket, the zone
builder and the converter registry change state, plus joda-time's global configuration (`DateTimeZone.setDefault`,
`DateTimeUtils.setCurrentMillisFixed` and the like).

The hints state exactly that, so that the analysis of a project that uses joda-time sees, for example:

- `dateTime.plusDays(1)` does not modify `dateTime`;
- `localDate.compareTo(other)` modifies neither `localDate` nor `other`;
- `formatter.print(localDate)` modifies neither the formatter nor `localDate`;
- `formatter.printTo(buffer, instant)` modifies `buffer`, and nothing else;
- `mutableDateTime.addDays(1)` modifies `mutableDateTime`;
- `DateTimeZone.setDefault(zone)` has a static side effect; `DateTimeZone.forID("Europe/Brussels")` has none.

## Why the hints are needed: what maddi computes on joda-time's source

A source run of 2.15.0 (`TestJodaTime`, see Regenerating) computes, for every method, whether it modifies its
receiver and each of its parameters. On the 4,878 receivers and parameters that both the source run and the hints
cover:

| | maddi, from the source | the hints |
|---|---|---|
| modified | 1,565 | 387 |
| not modified | 3,313 | 4,491 |
| modified according to maddi, not modified in the hints | 1,178 | |
| not modified according to maddi, modified in the hints | 0 | |

Some of the 1,178 corrections, counted on the same 4,878:

| | maddi, from the source | the hints |
|---|---|---|
| receiver of a `DateTime` method (71) | 50 modified: every `plusX`, `minusX`, `withX`, ... | none modified |
| a `ReadablePartial` parameter (93) | 68 modified | none modified |
| a `DateTimeZone` parameter (65) | 60 modified | none modified |
| a `Chronology` parameter (56) | 37 modified | none modified |
| receiver of a `MutableDateTime` method (54) | 45 modified | 44 modified (the property accessors are not) |

Two causes, both in maddi, produce all of them:

1. **Caches.** joda-time fills caches as it runs: `BasicChronology` a table of years, `CachedDateTimeZone` a table of
   zone offsets, `LocalDate` its hash code, `Partial` its formatter, `ISOChronology.getInstance` and the other
   factories a map from zone to chronology, `DateTimeFormat.forPattern` a map from pattern to formatter. maddi
   computes every method that fills one as modifying, and every method that calls such a method too:
   `LocalDate.getYear()` reaches the year table, so maddi has it modify its receiver. A caller cannot tell whether a
   cache was filled, so filling one does not modify anything. Marking the cache fields `@IgnoreModifications` in
   joda-time's source does not help: an element write into an array field so marked still counts
   (`TestIgnoreModificationsArrayField`, maddi-mod #215).
2. **Calls through abstract types.** Every operation of joda-time ends in a call on an abstract `Chronology`,
   `DateTimeField` or `DurationField`. Some implementations of those abstract methods fill a cache or (for the
   `int[]` methods of `DateTimeField`) write into an argument, and maddi gives the abstract method, and every caller,
   the union of all of them (`TestAbstractMethodLoopThroughCopy`, maddi-mod #215).

The hints correct both, row by row, in the table at the end. The source run itself does not change: a type parsed
from source takes no hints.

## How the hints were checked

Two independent checks, besides reading joda-time's source for every row of the table.

**joda-time's own test suites.** Each suite was run with every write recorded: for each public method, whether
the receiver or an argument, or an object reachable from them, was written during the call. A write proves the
target modified; no write proves nothing (the tests may not have exercised it). The result, compared with the
hints:

| | 2.15.0 (4,236 tests, all pass) | 1.6 (3,496 tests, see below) |
|---|---|---|
| "not modified" in the hints, and the method was called | 3,007 | 2,820 |
| ... of which a write was seen | 162 | 141 |
| ... ... into a cache (the tables, `iHash`, `iFormatter`, `iWithUTC`, the zone and name maps) | 159 | 141 |
| ... ... in a call into the JDK, wrongly counted as a write (below) | 3 | 0 |
| "modified" in the hints, and the method was called | 306 | 315 |
| ... of which a write was seen | 302 | 309 |
| public methods called by the tests that have no hint | 0 | 0 |

- The 3 JDK cases: `LocalDate.fromDateFields(Date)` and `LocalDateTime.fromDateFields(Date)` pass the date to
  `Calendar.setTime(Date)`, and `LocalDateTime.toDate(TimeZone)` passes the zone to `Calendar.getInstance(TimeZone)`.
  The recorder does not follow writes inside the JDK and assumes both calls write their argument. In the JDK's
  source, `setTime` only calls `date.getTime()`, and `getInstance` only stores and reads the zone. The hints keep "not
  modified".
- The "modified" methods with no write seen (4 in 2.15.0, 6 in 1.6) are of two kinds.
  `DateTimeFormatterBuilder.append(DateTimePrinter, DateTimeParser)` and `DateTimeParserBucket.computeMillis()` were
  called only in ways that end before the write (an exception, nothing to compute); their source writes the
  receiver. The others are implementations that never write, of an interface or base method that is stated
  modifying because other implementations do: `PeriodFormatterBuilder.Literal.parseInto` writes nothing into its
  `ReadWritablePeriod`, where `PeriodParser.parseInto` in general does; `GJChronology.CutoverField.add` returned its
  `int[]` unchanged in the one call made. A caller of the interface method must assume the write.
- 1.6's suite was compiled from the `v1.6.0` sources with `--release 8` and run on JDK 27. 20 of its tests fail and 2
  end in an error, with or without the recording: the JDK's locale data has changed (`BST` is now printed as
  `+01:00`, `AM` as `am`) and `CalendarConverter`'s tests reflect into `java.util`.

**A project using joda-time.** `TestJodaTimeHints` and `TestJodaTime16Hints`, next section.

## The effect on a project using joda-time

`TestJodaTimeHints` (maddi-mod, maddi-modification-analyzer) analyses a class of ten two-parameter methods that
call joda-time, and records for each of the 20 parameters whether the analysis computes it modified (M) or not (U).

| method of the test class | what it does | without the hints | with the hints |
|---|---|---|---|
| `before(DateTime a, DateTime b)` | `a.plusDays(1).isBefore(b)` | MM | UU |
| `zone(DateTime d, DateTimeZone z)` | `d.withZone(z)` | MM | UU |
| `year(LocalDate d, DateTimeFormatter f)` | `f.print(d); d.getYear()` | MM | UU |
| `compare(LocalDate a, LocalDate b)` | `a.compareTo(b)` | UU | UU |
| `print(DateTimeFormatter f, ReadableInstant i)` | `f.print(i)` | MM | UU |
| `append(DateTimeFormatter f, StringBuffer sb)` | `f.printTo(sb, 0L)` | MM | UM |
| `days(ReadablePartial a, ReadablePartial b)` | `Days.daysBetween(a, b).getDays()` | MM | UU |
| `sum(Period a, Period b)` | `a.plus(b)` | MM | UU |
| `bump(MutableDateTime m, int days)` | `m.addDays(days)` | MU | MU |
| `copy(MutableDateTime m, ReadableInstant i)` | `m.setMillis(i)` | MM | MU |

Without the hints 14 of the 20 parameters are wrong, all in the same direction: a parameter that is only read
is reported modified. With the hints all 20 are right. "Without" was measured by moving
`analyzedPackageFiles/libs/jodatime` aside and rerunning the test (2026-12-10).

## How the two versions share one set of hints

The hints are composed from the 2.15.0 jar. A hint is matched to a project's joda-time by class name and method
signature, and a hinted method that the loaded jar does not have is skipped with a warning
(`LoadAnalysisResults`). Measured with `javap -public` on both jars:

| | 1.6 | 2.15.0 |
|---|---|---|
| public classes | 138 | 145 |
| public classes the other version lacks | 0 | 7 (`YearMonth`, `MonthDay` and their `Property`, `IllegalInstantException`, `DateTimeUtils.MillisProvider`, `tz.ZoneInfoLogger`) |
| public members | 3,434 | 3,782 |
| public members with no same-signature counterpart in the other version | 87 | 435 |

The member counts include the bridge methods javac generates, which hide one real gap. joda-time 1.6 predates
generics, so it declares `compareTo(Object)`. 2.15.0 declares `compareTo(ReadablePartial)` (and
`compareTo(ReadableInstant)`, `compareTo(ReadableDuration)`, ...) plus a generated bridge `compareTo(Object)`, and
the hints carry the declared method only. So on 1.6 these methods get no hint:

- `compareTo(Object)` on `LocalDate`, `LocalDateTime`, `LocalTime`, `AbstractInstant` (so every `DateTime`),
  `AbstractPartial`, `AbstractDuration`, `BaseSingleFieldPeriod`, the duration fields, and the interfaces
  `ReadableInstant`, `ReadableDuration`, `DurationField`;
- the static `Chronology.getISO()`, `getGregorian()`, `getBuddhist()` and the like, 18 methods removed in 2.0;
- `MutableDateTime.toString()`, `BasePeriod.size()`, `BasePeriod.getFieldType(int)`.

The rest of 1.6's public API matches a hint. `TestJodaTime16Hints` runs the test of the previous section against
the 1.6 jar (Gradle task `testJodaTime16`) and gets the same 20 verdicts, `compare(LocalDate, LocalDate)` included:
there the unhinted `compareTo(Object)` still comes out not modifying either side.

A method without a hint keeps maddi's default for a library method. On a class whose type-level verdict the hints
state (every class in the table), that verdict still holds for the class; only the method's own verdict is the
default one.

A separate set for 1.6 would close that gap, at the cost of a second copy of every class under the same names;
not done.

## What the hints do not state

- **Independence is the computed one** on the mutable and shared classes (`@Container` rows): a method of
  `ReadableInstant` is not stated independent of its receiver. On the value classes it follows from the
  immutability (`@ImmutableContainer(hc = true)` implies `@Independent(hc = true)`).
- **`PeriodType.addIndexedField` and `setIndexedField`** write into their `int[]` argument, but `PeriodType` is
  stated `@ImmutableContainer`, which says no argument is modified. Both are package-private, so no hint is printed
  for them and no project can call them.
- **The compiler warns** when it compiles the hints: an immutable class (`Interval`, `Months`, `DateMidnight.Property`,
  ...) extends a base class that is not (`BaseInterval`, `BaseSingleFieldPeriod`, ...), because the same base class
  serves the mutable classes; and `DateTimeZone`, stated immutable, has three static `@Modified` methods (`setDefault`,
  `setProvider`, `setNameProvider`), which change joda-time's global configuration. Both are what joda-time does.

## Hand edits: arguments a method may return

Analysing joda-time's source, maddi links the result of a method to an argument it returns. The composed hints do not
carry that link: the hint printer writes `@Independent(dependentReturnValue = true)` only from a value that the
analysis of source code never fills (maddi-mod#222, `TestReturnedArgumentModified`). A project calling such a method
and writing into the result would then be computed as leaving its own argument unmodified.

`corpus/scripts/returned-argument-hint-edits.py` (maddi) adds the annotation to the composed hint files. For
joda-time it marks, with `dependentReturnValue = true`:

| method | what it returns |
|---|---|
| `DateTimeUtils.getReadableInterval(interval)` | `interval` itself when it is not null; a `MutableInterval` passed in comes back |
| `add`, `addWrapField`, `addWrapPartial`, `set(partial, index, int[] values, int)` and `set(partial, index, int[] values, String, Locale)` of `DateTimeField`, `BaseDateTimeField`, `DelegatedDateTimeField`, `UnsupportedDateTimeField`, `ZeroIsMaxDateTimeField` | the `values` array it was given, after writing into it (`UnsupportedDateTimeField` throws instead) |

How the list was made: a scan of every public method of joda-time 2.15.0 whose return expression reaches a parameter
(directly, through a local variable, a cast, a conditional or another method), leaving out return types the hints
state immutable; 37 methods, each read in the source. The other hits return a new object (`Chronology.get(partial,
instant)` returns a new `int[]`, the converter lookups return a converter), or `this` (the builders).

Checked by `TestJodaTimeHints`, method `interval`: without the edit the `MutableInterval` passed in comes out
unmodified, with it modified. Writing into the returned `int[]` still comes out unmodified, a maddi bug pinned by
`TestResultOfReturnedArgumentWritten` (maddi-mod#222); it does no harm here, because these methods already state
`values` as modified.

## The rules

`corpus/scripts/jodatime-expected-table.py` (maddi) writes the table from the source run; its header lists, for every
kind of row, what was checked in joda-time's source. In short, the first matching row wins:

- Type rows. `@ImmutableContainer(hc = true)`: the value classes, whose methods modify nothing, neither the receiver
  nor an argument; `hc`, because each holds an abstract `Chronology`, `DateTimeZone` or field that a subclass outside
  joda-time may implement. `@Immutable(hc = true)`: the immutable classes with a public method that writes into an
  argument (a `DateTimeField`'s `add` and `set` into their `int[] values`, a formatter's or printer's `printTo` into
  its buffer). `@UtilityClass`: the classes of static factories. `@FinalFields @Container` on the interfaces and
  abstract classes shared by mutable and immutable classes (`ReadableInstant`, `AbstractInstant`, ...), and
  `@Container` on `MutableDateTime`, `MutableInterval`, `MutablePeriod`: no immutability claim, no argument modified.
- Member rows `type#method` and `type#*`: a method's modification of its receiver, or its `@StaticSideEffects`. They
  state the queries of the shared interfaces, the property accessors of `MutableDateTime` and the static factories
  that fill a cache as not modifying, and the global setters as modifying with a static side effect. `*#*` removes
  `@StaticSideEffects` from every other method and constructor: maddi computes it for every method that reaches
  `DateTimeZone.getDefault()`, which fills the default zone on first use, a cache.
- Parameter rows `type#method(T)`: a parameter whose declared type is `T` is not modified. `T` is a read-only
  interface (`ReadablePartial`, ...) or an immutable class, in every method; or a named case (`getMaximumValue(int[])`,
  `equals(Object)`, ...).

Member rows on static methods and on `@StaticSideEffects`, parameter rows, and rows that reach constructors were
added to `ComposeAnalysisHints` for joda-time. No other library's table has such rows, so their hints do not change.

## Regenerating

1. Source: `git clone https://github.com/JodaOrg/joda-time.git <test-oss>/joda-time` at tag `v2.15.0`, and
   `git worktree add <test-oss>/joda-time-1.6 v1.6.0` for the 1.6 run. No build is needed; the run reads the
   sources (`src/main/java`, and `JodaTime/src/java` for 1.6).
2. Source runs: `JODA_RESULTS_DIR=<results> ./gradlew :maddi-run-analysis:slowTest --tests '*TestJodaTime'`
   (maddi-mod) writes `<results>/2.15.0` and `<results>/1.6`; about 3 minutes each. Only `2.15.0` is used below; the
   1.6 run is there to compare the versions.
3. `python3 corpus/scripts/jodatime-expected-table.py <results>/2.15.0` (maddi) and paste its rows over the table
   below.
4. `./gradlew :maddi-aapi-parser:composeAnalysisHints`
   `-Pmaddi.compose.anchor=org.joda.time.DateTime,org.joda.convert.FromString`
   `-Pmaddi.compose.packages=org.joda.time`
   `-Pmaddi.compose.target=io.codelaser.maddi.aapi.archive.libs.jodatime`
   `-Pmaddi.compose.out=<tmp> -Pmaddi.compose.preload=<results>/2.15.0 -Pmaddi.compose.notes=<this file>`,
   then copy the `*.java` here.
5. `python3 corpus/scripts/returned-argument-hint-edits.py maddi-aapi-archive/src/main/java/io/codelaser/maddi/aapi/archive/libs`
   (maddi): the hand edits of §Hand edits.
6. `:maddi-aapi-archive:compileJava`, then `:maddi-aapi-parser:compileAnalysisHints`, then
   `TestAnalysisHintsCompiler` / `TestAnalysisHintsComposer`, `TestJodaTimeHints` and the Gradle task
   `testJodaTime16` (maddi-modification-analyzer).

Registries: `compileOnly("joda-time:joda-time:2.15.0")` and `requires static org.joda.time` in
`maddi-aapi-archive`; `testImplementation` of joda-time and joda-convert in `maddi-aapi-parser`;
`CompileAnalysisHints.LIBRARIES` plus its inspector factory; `LoadAnalysisResults.ANALYZED_RESULTS`.

## The EXPECTED table

The computed cell summarises the 2.15.0 source run over the row's classes (count in parentheses); member and
parameter rows say "see the hint", whose comment carries what was computed.

| pattern | computed | expected | gap |
|---|---|---|---|
| `org.joda.time.chrono.AssembledChronology.Fields` | see the hint | no immutability claim | mutable: assemble and copyFieldsFrom fill it while a chronology is built |
| `org.joda.time.DateMidnight` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTime` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalDate` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalDateTime` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalTime` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.MonthDay` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Partial` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.TimeOfDay` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.YearMonth` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.YearMonthDay` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateMidnight.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTime.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalDate.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalDateTime.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.LocalTime.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.MonthDay.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Partial.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.TimeOfDay.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.YearMonth.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.YearMonthDay.Property` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Instant` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Duration` | mutable @Dependent @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Period` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Interval` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Years` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Months` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Weeks` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Days` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Hours` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Minutes` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Seconds` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.PeriodType` | mutable @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTimeFieldType` | @Immutable(hc = true) (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DurationFieldType` | @Immutable(hc = true) (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTimeComparator` | @Immutable(hc = true) (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTimeZone` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.tz.CachedDateTimeZone` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.tz.FixedDateTimeZone` | @FinalFields @Dependent @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.Chronology` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.chrono.*` | @FinalFields @Dependent (24), @FinalFields @Dependent @Container (8), mutable @Dependent (5), @FinalFields (eventual) @Dependent @Container (3), mutable @Dependent @Container (2), @Immutable(hc = true) (2) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DurationField` | @FinalFields @Independent(hc = true) @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.BaseDurationField` | @FinalFields @Independent(hc = true) @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.DecoratedDurationField` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.DelegatedDurationField` | @FinalFields @Dependent (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.MillisDurationField` | @FinalFields @Dependent @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.PreciseDurationField` | @FinalFields (eventual) @Independent(hc = true) @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.ScaledDurationField` | @FinalFields (eventual) @Dependent @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.field.UnsupportedDurationField` | mutable @Dependent @Container (1) | @ImmutableContainer(hc = true) | immutable: every operation returns a new object; no method modifies an argument |
| `org.joda.time.DateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.DateTimePrinter` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.DateTimeParser` | @FinalFields @Independent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.PeriodPrinter` | @FinalFields @Independent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.PeriodParser` | @FinalFields @Independent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.BaseDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.DecoratedDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.DelegatedDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.DividedDateTimeField` | @FinalFields @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.ImpreciseDateTimeField` | @FinalFields @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.LenientDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.OffsetDateTimeField` | @FinalFields (eventual) @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.PreciseDateTimeField` | @FinalFields @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.PreciseDurationDateTimeField` | @FinalFields @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.RemainderDateTimeField` | @FinalFields @Dependent @Container (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.SkipDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.SkipUndoDateTimeField` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.StrictDateTimeField` | @FinalFields (eventual) @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.UnsupportedDateTimeField` | mutable @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.ZeroIsMaxDateTimeField` | @FinalFields (eventual) @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.DateTimeFormatter` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.format.PeriodFormatter` | @FinalFields @Dependent (1) | @Immutable(hc = true) | immutable; a method writes into an argument (an int[], a buffer, a target) |
| `org.joda.time.field.FieldUtils` | @Immutable(hc = true) (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.format.DateTimeFormat` | @FinalFields @Independent (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.format.ISODateTimeFormat` | @Immutable(hc = true) (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.format.ISOPeriodFormat` | mutable @Dependent @Container (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.format.PeriodFormat` | @FinalFields @Dependent @Container (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.format.FormatUtils` | @Immutable(hc = true) (1) | @UtilityClass | static factories and helpers only |
| `org.joda.time.ReadableInstant` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.ReadableDateTime` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.ReadablePartial` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.ReadableDuration` | @Immutable(hc = true) (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.ReadablePeriod` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.ReadableInterval` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractInstant` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractDateTime` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractDuration` | @Immutable(hc = true) (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractInterval` | @FinalFields @Dependent @Container (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractPartial` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.base.AbstractPeriod` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.field.AbstractReadableInstantFieldProperty` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.field.AbstractPartialFieldProperty` | @FinalFields @Dependent (1) | @FinalFields @Container | implemented by mutable and immutable classes alike; declares no field; no method modifies an argument |
| `org.joda.time.MutableDateTime` | mutable @Dependent (1) | @Container | mutable; no method modifies an argument, only the receiver |
| `org.joda.time.MutableInterval` | mutable @Dependent (1) | @Container | mutable; no method modifies an argument, only the receiver |
| `org.joda.time.MutablePeriod` | mutable @Dependent (1) | @Container | mutable; no method modifies an argument, only the receiver |
| `org.joda.time.DateTimeZone#setDefault` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeZone#setProvider` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeZone#setNameProvider` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeUtils#setCurrentMillisSystem` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeUtils#setCurrentMillisFixed` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeUtils#setCurrentMillisOffset` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeUtils#setCurrentMillisProvider` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.DateTimeUtils#setDefaultTimeZoneNames` | see the hint | @Modified @StaticSideEffects | changes joda-time's global configuration |
| `org.joda.time.tz.ZoneInfoLogger#set` | see the hint | @Modified @StaticSideEffects | sets the logger's per-thread verbose flag |
| `org.joda.time.tz.ZoneInfoCompiler#main` | see the hint | @Modified @StaticSideEffects | compiles zone files, writes files and the logger |
| `org.joda.time.DateTimeZone#getDefault` | see the hint | @NotModified | fills the default zone on first use, a cache |
| `org.joda.time.DateTimeZone#getProvider` | see the hint | @NotModified | fills the provider on first use, a cache |
| `org.joda.time.DateTimeZone#getNameProvider` | see the hint | @NotModified | fills the name provider on first use, a cache |
| `org.joda.time.DateTimeZone#getAvailableIDs` | see the hint | @NotModified | a query through the provider, filled on first use |
| `org.joda.time.DateTimeZone#forID` | see the hint | @NotModified | a lookup through the provider, filled on first use |
| `org.joda.time.DateTimeZone#forTimeZone` | see the hint | @NotModified | a lookup through the provider, filled on first use |
| `org.joda.time.DateTimeZone#forOffsetHours` | see the hint | @NotModified | a factory |
| `org.joda.time.DateTimeZone#forOffsetHoursMinutes` | see the hint | @NotModified | a factory |
| `org.joda.time.DateTimeZone#forOffsetMillis` | see the hint | @NotModified | a factory |
| `org.joda.time.DateTimeUtils#getDefaultTimeZoneNames` | see the hint | @NotModified | fills the default names on first use, a cache |
| `org.joda.time.Years#parseYears` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Months#parseMonths` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Weeks#parseWeeks` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Days#parseDays` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Hours#parseHours` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Minutes#parseMinutes` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.Seconds#parseSeconds` | see the hint | @NotModified | parses with a static final formatter built when the class loads; a formatter is immutable |
| `org.joda.time.chrono.BuddhistChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.CopticChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.EthiopicChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.GJChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.GregorianChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.ISOChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.IslamicChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.JulianChronology#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.chrono.GJChronology#getInstanceUTC` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.field.UnsupportedDateTimeField#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.field.UnsupportedDurationField#getInstance` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#standard` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearMonthDayTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearMonthDay` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearWeekDayTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearWeekDay` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearDayTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#yearDay` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#dayTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#time` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#years` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#months` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#weeks` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#days` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#hours` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#minutes` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#seconds` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#millis` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.PeriodType#forFields` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#forPattern` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#forStyle` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#patternForStyle` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#shortDate` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#shortTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#shortDateTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#mediumDate` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#mediumTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#mediumDateTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#longDate` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#longTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#longDateTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#fullDate` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#fullTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.DateTimeFormat#fullDateTime` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.ISOPeriodFormat#standard` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.ISOPeriodFormat#alternate` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.ISOPeriodFormat#alternateExtended` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.ISOPeriodFormat#alternateWithWeeks` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.ISOPeriodFormat#alternateExtendedWithWeeks` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.PeriodFormat#getDefault` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.format.PeriodFormat#wordBased` | see the hint | @NotModified | a factory that fills a cache of its class: callers cannot see the cache, so nothing is modified |
| `org.joda.time.MutableDateTime#era` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#centuryOfEra` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#yearOfCentury` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#yearOfEra` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#year` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#weekyearOfCentury` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#weekyear` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#monthOfYear` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#weekOfWeekyear` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#dayOfYear` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#dayOfMonth` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#dayOfWeek` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#hourOfDay` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#minuteOfDay` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#minuteOfHour` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#secondOfDay` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#secondOfMinute` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#millisOfDay` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#millisOfSecond` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.MutableDateTime#property` | see the hint | @NotModified | returns a Property over the receiver, changes nothing (the Property's set/add methods do) |
| `org.joda.time.base.BasePartial#toString` | see the hint | @NotModified | formats the partial, changes nothing |
| `org.joda.time.ReadableInstant#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.ReadableDateTime#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.ReadablePartial#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.ReadableDuration#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.ReadablePeriod#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.ReadableInterval#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractInstant#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractDateTime#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractDuration#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractInterval#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractPartial#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.base.AbstractPeriod#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.field.AbstractReadableInstantFieldProperty#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.field.AbstractPartialFieldProperty#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.DateTimeUtils.MillisProvider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.tz.Provider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.tz.NameProvider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.tz.DefaultNameProvider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.tz.ZoneInfoProvider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.tz.UTCProvider#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.format.DateTimePrinter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.format.DateTimeParser#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.format.PeriodPrinter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.format.PeriodParser#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.Converter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.InstantConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.PartialConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.DurationConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.PeriodConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.IntervalConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.convert.AbstractConverter#*` | see the hint | @NotModified | every method it declares is a query: it returns a value or a new object and changes nothing |
| `org.joda.time.*#*` | see the hint | no @StaticSideEffects | no @StaticSideEffects: the only global state these methods write is DateTimeZone's default zone, provider and name provider, each filled on first use and never changed except by the setters above |
| `org.joda.time.*#*(org.joda.time.ReadableInstant)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadableInstant |
| `org.joda.time.*#*(org.joda.time.ReadableDateTime)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadableDateTime |
| `org.joda.time.*#*(org.joda.time.ReadablePartial)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadablePartial |
| `org.joda.time.*#*(org.joda.time.ReadableDuration)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadableDuration |
| `org.joda.time.*#*(org.joda.time.ReadablePeriod)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadablePeriod |
| `org.joda.time.*#*(org.joda.time.ReadableInterval)` | see the hint | @NotModified | read-only: no method of joda-time modifies a ReadableInterval |
| `org.joda.time.*#*(org.joda.time.Chronology)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Chronology |
| `org.joda.time.*#*(org.joda.time.DateTimeZone)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimeZone |
| `org.joda.time.*#*(org.joda.time.DateTimeField)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimeField |
| `org.joda.time.*#*(org.joda.time.DurationField)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DurationField |
| `org.joda.time.*#*(org.joda.time.DateTimeFieldType)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimeFieldType |
| `org.joda.time.*#*(org.joda.time.DurationFieldType)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DurationFieldType |
| `org.joda.time.*#*(org.joda.time.PeriodType)` | see the hint | @NotModified | read-only: no method of joda-time modifies a PeriodType |
| `org.joda.time.*#*(org.joda.time.format.DateTimeFormatter)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimeFormatter |
| `org.joda.time.*#*(org.joda.time.format.PeriodFormatter)` | see the hint | @NotModified | read-only: no method of joda-time modifies a PeriodFormatter |
| `org.joda.time.*#*(org.joda.time.format.DateTimePrinter)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimePrinter |
| `org.joda.time.*#*(org.joda.time.format.DateTimeParser)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTimeParser |
| `org.joda.time.*#*(org.joda.time.format.PeriodPrinter)` | see the hint | @NotModified | read-only: no method of joda-time modifies a PeriodPrinter |
| `org.joda.time.*#*(org.joda.time.format.PeriodParser)` | see the hint | @NotModified | read-only: no method of joda-time modifies a PeriodParser |
| `org.joda.time.*#*(org.joda.time.tz.Provider)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Provider |
| `org.joda.time.*#*(org.joda.time.tz.NameProvider)` | see the hint | @NotModified | read-only: no method of joda-time modifies a NameProvider |
| `org.joda.time.*#*(org.joda.time.DateTimeUtils.MillisProvider)` | see the hint | @NotModified | read-only: no method of joda-time modifies a MillisProvider |
| `org.joda.time.*#*(org.joda.time.DateMidnight)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateMidnight |
| `org.joda.time.*#*(org.joda.time.DateTime)` | see the hint | @NotModified | read-only: no method of joda-time modifies a DateTime |
| `org.joda.time.*#*(org.joda.time.LocalDate)` | see the hint | @NotModified | read-only: no method of joda-time modifies a LocalDate |
| `org.joda.time.*#*(org.joda.time.LocalDateTime)` | see the hint | @NotModified | read-only: no method of joda-time modifies a LocalDateTime |
| `org.joda.time.*#*(org.joda.time.LocalTime)` | see the hint | @NotModified | read-only: no method of joda-time modifies a LocalTime |
| `org.joda.time.*#*(org.joda.time.MonthDay)` | see the hint | @NotModified | read-only: no method of joda-time modifies a MonthDay |
| `org.joda.time.*#*(org.joda.time.Partial)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Partial |
| `org.joda.time.*#*(org.joda.time.TimeOfDay)` | see the hint | @NotModified | read-only: no method of joda-time modifies a TimeOfDay |
| `org.joda.time.*#*(org.joda.time.YearMonth)` | see the hint | @NotModified | read-only: no method of joda-time modifies a YearMonth |
| `org.joda.time.*#*(org.joda.time.YearMonthDay)` | see the hint | @NotModified | read-only: no method of joda-time modifies a YearMonthDay |
| `org.joda.time.*#*(org.joda.time.Instant)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Instant |
| `org.joda.time.*#*(org.joda.time.Duration)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Duration |
| `org.joda.time.*#*(org.joda.time.Period)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Period |
| `org.joda.time.*#*(org.joda.time.Interval)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Interval |
| `org.joda.time.*#*(org.joda.time.Years)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Years |
| `org.joda.time.*#*(org.joda.time.Months)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Months |
| `org.joda.time.*#*(org.joda.time.Weeks)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Weeks |
| `org.joda.time.*#*(org.joda.time.Days)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Days |
| `org.joda.time.*#*(org.joda.time.Hours)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Hours |
| `org.joda.time.*#*(org.joda.time.Minutes)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Minutes |
| `org.joda.time.*#*(org.joda.time.Seconds)` | see the hint | @NotModified | read-only: no method of joda-time modifies a Seconds |
| `org.joda.time.*#equals(java.lang.Object)` | see the hint | @NotModified | compares, reading the other object; at most it fills a cache |
| `org.joda.time.format.DateTimeFormatterBuilder#append(org.joda.time.format.DateTimeParser[])` | see the hint | @NotModified | copies the parsers out of the array, never writes it |
| `org.joda.time.*#getMaximumValue(int[])` | see the hint | @NotModified | reads the values of the partial, writes none |
| `org.joda.time.*#getMinimumValue(int[])` | see the hint | @NotModified | reads the values of the partial, writes none |
| `org.joda.time.*#validate(int[])` | see the hint | @NotModified | checks the values of the partial, writes none |
| `org.joda.time.convert.*#getPartialValues(java.lang.Object)` | see the hint | @NotModified | reads the object it converts (a Calendar through getTime(), which the JDK hints call @NotModified) |
| `org.joda.time.format.DateTimeFormatterBuilder#appendTimeZoneName(java.util.Map)` | see the hint | @NotModified | stores the map and only reads it, when parsing |
| `org.joda.time.format.DateTimeFormatterBuilder#appendTimeZoneShortName(java.util.Map)` | see the hint | @NotModified | stores the map and only reads it, when parsing |
| `org.joda.time.LocalDate#fromDateFields(java.util.Date)` | see the hint | @NotModified | reads the date; the computed @Modified comes from the JDK hints, which leave Date.getTime() unannotated |
| `org.joda.time.LocalDateTime#fromDateFields(java.util.Date)` | see the hint | @NotModified | reads the date; the computed @Modified comes from the JDK hints, which leave Date.getTime() unannotated |
| `org.joda.time.LocalDateTime#toDate(java.util.TimeZone)` | see the hint | @NotModified | hands the zone to Calendar.getInstance, which does not modify it |
