# commons-configuration 1.4: analysis hints

Status: 2026-12-10. Covers the hint files next to this report and their compiled results in
`src/main/resources/.../analyzedPackageFiles/libs/commonsconfiguration`, which are packed into `libs.jar`: every maddi
run loads them. They describe commons-configuration 1.4 (`commons-configuration:commons-configuration:1.4`): the
packages `org.apache.commons.configuration.*`. The commons libraries it builds on (collections, lang, logging,
digester, beanutils, codec, jxpath) have no hints. `web.AppletConfiguration` has no hint: it extends
`java.applet.Applet`'s API, which the JDK no longer has.

## What the hints state

For every public method of commons-configuration: whether it modifies its receiver, and each of its parameters.
They are maddi's verdicts computed from commons-configuration's source, with 15 corrections where that computation is
wrong (the table at the end, one reason per row), and 61 parameters marked by hand as possibly returned by their
method (§Hand edits).

The hints state what commons-configuration's own code does. The getters of the `Configuration` interface
(`getProperty`, `getString`, `getInt`, `containsKey`, `isEmpty`, `getKeys`, ...) and of the classes implementing it
stay "modifies the receiver", in every class that can be a file-based configuration at run time: a file-based
configuration (`PropertiesConfiguration`, `XMLConfiguration`, `INIConfiguration`, ...) reloads its content inside
`getProperty` when its reloading strategy reports that the file changed, and every getter goes through `getProperty`.
Consequence for a project using commons-configuration: a call such as `config.getString("key")` marks `config` as
modified. The typed getters (`getString`, `getInt`, `getList`, ...) are declared once, in `AbstractConfiguration`, so
they say "modifies" for every class, including those that never reload. `getProperty` itself says "does not modify"
in the classes that never reload: `MapConfiguration` (computed), and the web configurations (`ServletConfiguration`
and its three siblings, corrected).

## Why the hints need corrections: what maddi computes on commons-configuration's source

The source run (`TestCommonsConfiguration`, see Regenerating) analyses commons-configuration's `src/java`. Two kinds of
error, corrected by the table:

**"Does not modify" where commons-configuration's code modifies** (7 rows, the unsafe direction). Each cause is a maddi
bug, pinned by a failing test in maddi-mod#222:

| cause | where | failing test (maddi-mod#222) |
|---|---|---|
| the reader or writer is wrapped in a subclass of `LineNumberReader` / `FilterWriter`, whose constructor passes it to `super(in)`; reading or writing through the wrapper reaches the wrapped one | `PropertiesConfigurationLayout.load(Reader)`, `save(Writer)` | `TestModificationThroughWrapperSubclass` |
| the SAX parser calls back a content handler that is an inner class of the configuration; the handler calls `setProperty` on the configuration. maddi does not count such a write by an inner class's method even when it is called directly | `XMLPropertiesConfiguration.load(Reader)`, `plist.XMLPropertyListConfiguration.load(Reader)` | `TestModificationByInnerClassMethod` |
| commons-beanutils calls the bean's setters; commons-beanutils has no hints, and maddi assumes a library method without hints leaves an argument declared `Object` unmodified | `beanutils.BeanHelper.initBean(bean, data)`, the bean | `TestLibraryObjectParameterModified` |
| the method finds the stored entry holding the same object (`==`) and removes a listener from it | `CombinedConfiguration.removeConfiguration(Configuration)` | `TestModificationOfArgumentFoundByIdentity` |
| the constructor walks the collection with `iterator()` and calls `addConfiguration` on each element, which writes it | `new CompositeConfiguration(Collection)` | `TestModificationOfCollectionElements` |

**"Modifies" where commons-configuration's code only reads** (8 rows, the safe direction, corrected only where the
source shows reads alone): the four web configurations' `getProperty`, `BaseWebConfiguration.containsKey` and
`isEmpty` (they read one parameter of the servlet object they wrap), `XMLConfiguration.getRootElementName` and
`ConfigurationFactory.getConfiguration`. `PropertiesConfigurationLayout`'s getters (`getComment`, `isSingleLine`,
...) keep "modifies": for an unknown key they add an entry to the layout.

## How the hints were checked

Besides reading the source for every row: commons-configuration's own test suite (72 test classes, 1,077 tests) was
run with every write recorded: for each method, whether the receiver or an argument, or an object reachable from
them, was written during the call. A write proves the target modified; no write proves nothing. 5 tests fail with and
without the recording: 3 in `TestXMLConfiguration` and 1 in `TestConfigurationUtils` (the newer JDK's XML parser and
file paths), 1 in `TestBeanHelper` (it depends on test order). `TestAppletConfiguration` is left out (no `java.applet`).
hsqldb 1.8.0.10 replaces the declared 1.7.2.2, which calls `System.runFinalizersOnExit`, removed from the JDK.
Compared with the recorded writes:

| | maddi, from the source | the hints |
|---|---|---|
| "not modified", and the tests reached it | 951 | 628 |
| ... of which a write was seen | 15 | 2 |
| "modified", and the tests reached it | 763 | 510 |
| ... of which a write was seen | 489 | 353 |

The hints cover fewer methods than the source run: public methods only. The 2 writes left under "not modified" were
read in the source and are not modifications of commons-configuration's making: `PropertyConverter.toCalendar(value,
format)` passes a `Date` to `Calendar.setTime`, which makes the `Date` recompute its own cached fields;
`XPathExpressionEngine.prepareAdd` is written only by a mock subclass in the tests. Of the 157 "modified" with no write
seen, most are getters of the `Configuration` interface called on configurations without a reloading strategy (see
"What the hints state").

`TestCommonsConfigurationHints` (maddi-mod) analyses a project calling commons-configuration through the corrections.

## Hand edits: independence of parameters

Analysing commons-configuration's source, maddi links the result of a method to an argument it returns. The composed
hints do not carry that link: the hint printer writes `@Independent(dependentReturnValue = true)` only from a value
that the analysis of source code never fills (maddi-mod#222, `TestReturnedArgumentModified`). Without the edit, a
project doing `config.getList("key", myList).add("x")` is computed as leaving `myList` unmodified, although `getList`
returns `myList` itself when the key is missing.

`corpus/scripts/independence-hint-edits.py` (maddi) adds the annotation to the composed hint files; for
commons-configuration it changes 61 parameters:

| methods | parameter | annotation | what is returned |
|---|---|---|---|
| `getList(key, defaultValue)` in `Configuration`, `AbstractConfiguration`, `CompositeConfiguration`; in `DataConfiguration` every `getXxxList(key, defaultValue[, format])` and `getXxxArray(key, defaultValue[, format])`, and `getDate` / `getCalendar(key, defaultValue[, format])` | `defaultValue` | `dependentReturnValue = true` | `defaultValue` itself when the key is missing |
| `PropertyConverter.toDate(value, format)`, `toCalendar(value, format)`, `interpolate(value, config)` | `value` | `dependentReturnValue = true` | `value` itself when it already has the type asked for |
| `PropertyConverter.toIterator(value, delimiter)` | `value` | `dependentReturnValue = true` | an iterator over `value` when it is a collection |
| `ConfigurationConverter.getConfiguration(Properties)`, `getConfiguration(ExtendedProperties)`, `getMap(Configuration)`; `ConfigurationUtils.convertToHierarchical(Configuration)` | the argument | `dependentReturnValue = true` | a configuration or map that reads and writes the argument; `convertToHierarchical` returns the argument itself when it already is hierarchical |
| `tree.xpath.ConfigurationNodePointerFactory.createNodePointer(..., bean, ...)` (both) | `bean` | `dependentReturnValue = true` | a node pointer whose `setValue` writes the node |
| `query(root, key)` and `prepareAdd(root, key)` of `tree.ExpressionEngine`, `tree.DefaultExpressionEngine`, `tree.xpath.XPathExpressionEngine` | `root` | `hcReturnValue = true` | a new list, or a `NodeAddData`, holding nodes of the tree under `root` |
| `combine(node1, node2)` of `tree.NodeCombiner`, `OverrideCombiner`, `UnionCombiner` | both | `hcReturnValue = true` | a new node holding child nodes of the arguments |

Left out because the returned type cannot be modified: `getURL`, `getColor`, `toURL`, `toColor`, `toLocale`, ...;
`getProperties(key, defaults)` returns a new `Properties` that only reads `defaults` as its fallback.

How the list was made: a scan of every public method whose return expression reaches a parameter (directly, through a
local variable, a cast, a conditional or another method), leaving out return types that cannot be modified; 82
methods, each read in the source.

How it was checked: `TestCommonsConfigurationHints`, method `list`: `myList` comes out modified with the edit,
unmodified without it. Three other shapes stay unmodified even with the edit, because of maddi bugs pinned in
maddi-mod#222 (`TestResultOfReturnedArgumentWritten`): writing into an element of a returned array
(`config.getIntArray("k", myArray)[0] = 1`), and writing into a node from the list `query` returns. The third,
`PropertyConverter.toDate(myDate, "yyyy").setTime(0)` and the same with `toCalendar`, comes out unmodified whether the
caller declares the argument `Object` or `Date`; `DataConfiguration.getDate(key, myDate).setTime(0)`, with the same
annotation, comes out modified. Pinned by a failing test in maddi-mod (`TestHintReturnedObjectArgumentWritten`, in the
pull request that registers these hints). Which difference causes it is not known yet: `toDate` is static and its
parameter is declared `Object`, `getDate` is neither, and no hint separates the two.

The second kind of edit the script makes, a parameter whose elements the receiver keeps in a copy (see JETTY.md),
has no case in commons-configuration: no public method copies an argument into a new collection held by the
receiver.

## Regenerating

1. Source: `git clone --depth 1 --branch CONFIGURATION_1_4 https://github.com/apache/commons-configuration.git
   <test-oss>/commons-configuration-1.4`. No build is needed for the source run.
2. Source run: `TEST_OSS_ROOT=<test-oss> COMMONS_CONFIGURATION_RESULTS_DIR=<results> ./gradlew
   :maddi-run-analysis:slowTest --tests '*openjdkmain.TestCommonsConfiguration'` (maddi-mod) writes `<results>/1.4`.
3. `python3 corpus/scripts/commonsconfiguration-expected-table.py > <table>` (maddi); paste its rows over the table
   below.
4. `./gradlew :maddi-aapi-parser:composeAnalysisHints`
   `-Pmaddi.compose.anchor=org.apache.commons.configuration.Configuration,org.apache.commons.digester.Digester,org.apache.commons.lang.text.StrLookup,org.apache.commons.jxpath.JXPathContext,org.apache.commons.collections.Predicate,org.apache.commons.beanutils.DynaBean,org.apache.commons.logging.Log,javax.servlet.Servlet`
   `-Pmaddi.compose.packages=org.apache.commons.configuration`
   `-Pmaddi.compose.target=io.codelaser.maddi.aapi.archive.libs.commonsconfiguration`
   `-Pmaddi.compose.out=<tmp> -Pmaddi.compose.preload=<results>/1.4 -Pmaddi.compose.notes=<table>`,
   then copy the `*.java` here.
5. `python3 corpus/scripts/independence-hint-edits.py maddi-aapi-archive/src/main/java/io/codelaser/maddi/aapi/archive/libs`
   (maddi): the hand edits of §Hand edits. Steps 4 and 5 on the results of 2026-12-10 give the files here unchanged.
6. `:maddi-aapi-parser:compileAnalysisHints`, then `TestCommonsConfigurationHints` (maddi-modification-analyzer).

Registries: `compileOnly` of commons-configuration 1.4 (without its servlet 2.4 API: javax.servlet-api 4.0.1 holds its
types) in `maddi-aapi-archive`, on the class path through the existing `--add-reads` (the commons 1.x jars name no
module); the same as `testImplementation` in `maddi-aapi-parser` and `maddi-modification-analyzer`;
`CompileAnalysisHints.LIBRARIES` plus its inspector factory; `LoadAnalysisResults.ANALYZED_RESULTS`.

## The EXPECTED table

Member rows `type#method` set the receiver of every method of that name in the type; parameter rows
`type#method(ParamType)` every parameter of that type. "see the hint": the hint's comment carries what was computed.

| pattern | computed | expected | gap |
|---|---|---|---|
| `org.apache.commons.configuration.web.ServletConfiguration#getProperty` | see the hint | @NotModified | reads one init parameter (or request parameter) of the servlet object it wraps and splits it at the list delimiter; the computed @Modified comes from the servlet API call |
| `org.apache.commons.configuration.web.ServletContextConfiguration#getProperty` | see the hint | @NotModified | reads one init parameter (or request parameter) of the servlet object it wraps and splits it at the list delimiter; the computed @Modified comes from the servlet API call |
| `org.apache.commons.configuration.web.ServletFilterConfiguration#getProperty` | see the hint | @NotModified | reads one init parameter (or request parameter) of the servlet object it wraps and splits it at the list delimiter; the computed @Modified comes from the servlet API call |
| `org.apache.commons.configuration.web.ServletRequestConfiguration#getProperty` | see the hint | @NotModified | reads one init parameter (or request parameter) of the servlet object it wraps and splits it at the list delimiter; the computed @Modified comes from the servlet API call |
| `org.apache.commons.configuration.web.BaseWebConfiguration#containsKey` | see the hint | @NotModified | calls getProperty, which every web configuration implements by reading its servlet object |
| `org.apache.commons.configuration.web.BaseWebConfiguration#isEmpty` | see the hint | @NotModified | calls getKeys, which every web configuration implements by reading the parameter names of its servlet object |
| `org.apache.commons.configuration.XMLConfiguration#getRootElementName` | see the hint | @NotModified | returns the name of the DOM document's root element, or the stored name when there is no document |
| `org.apache.commons.configuration.ConfigurationFactory#getConfiguration` | see the hint | @NotModified | opens the configuration file, parses it with a new Digester into a new ConfigurationBuilder and returns the result; the factory's fields are only read |
| `org.apache.commons.configuration.XMLPropertiesConfiguration#load` | see the hint | @Modified | parses the input with a SAX parser whose content handler is an inner class of this configuration; the handler's callbacks call setProperty / add nodes on this configuration. maddi does not count a modification of the enclosing object made by a method of an inner class, even when that method is called directly (maddi-mod#222: TestModificationByInnerClassMethod) |
| `org.apache.commons.configuration.plist.XMLPropertyListConfiguration#load` | see the hint | @Modified | parses the input with a SAX parser whose content handler is an inner class of this configuration; the handler's callbacks call setProperty / add nodes on this configuration. maddi does not count a modification of the enclosing object made by a method of an inner class, even when that method is called directly (maddi-mod#222: TestModificationByInnerClassMethod) |
| `org.apache.commons.configuration.PropertiesConfigurationLayout#load(java.io.Reader)` | see the hint | @Modified | wraps the reader in a PropertiesReader (a LineNumberReader) and reads every line through the wrapper, which advances the reader it wraps. maddi does not carry a read through a subclass of a JDK reader, whose constructor passes the reader to super(in), back to the wrapped reader (maddi-mod#222: TestModificationThroughWrapperSubclass) |
| `org.apache.commons.configuration.PropertiesConfigurationLayout#save(java.io.Writer)` | see the hint | @Modified | wraps the writer in a PropertiesWriter (a FilterWriter) and writes every property through the wrapper, which writes to the writer it wraps. maddi does not carry a write through a subclass of a JDK writer, held in a local variable, back to the wrapped writer (maddi-mod#222: TestModificationThroughWrapperSubclass) |
| `org.apache.commons.configuration.beanutils.BeanHelper#initBean(java.lang.Object)` | see the hint | @Modified | sets the bean's properties through commons-beanutils (BeanUtils.setProperty), which calls the bean's setters. commons-beanutils has no hints, and maddi assumes a library method without hints does not modify an argument declared Object (maddi-mod#222: TestLibraryObjectParameterModified) |
| `org.apache.commons.configuration.CombinedConfiguration#removeConfiguration(org.apache.commons.configuration.Configuration)` | see the hint | @Modified | finds the stored entry holding this same object (==) and calls removeConfigurationListener(this) on it, which removes an element from the argument's listener list. maddi does not count the write on the stored object as a write on the argument (maddi-mod#222: TestModificationOfArgumentFoundByIdentity) |
| `org.apache.commons.configuration.CompositeConfiguration#<init>(java.util.Collection)` | see the hint | @Modified | walks the collection with iterator() and calls addConfiguration on each element, which calls setThrowExceptionOnMissing on it: the elements are written. maddi does not count an element taken out by iterator().next() and then written as a modification of the collection (maddi-mod#222: TestModificationOfCollectionElements) |
