# commons-beanutils 1.7.0: analysis hints

Status: 2026-12-11. Covers `OrgApacheCommonsBeanutils.java` next to this report and its compiled result in
`src/main/resources/.../analyzedPackageFiles/libs/commonsbeanutils`, packed into `libs.jar`: every maddi run loads it.
It describes commons-beanutils 1.7.0 (`commons-beanutils:commons-beanutils:1.7.0`), the version commons-configuration
1.4 declares, and only the two static facades of `org.apache.commons.beanutils`: `BeanUtils` and `PropertyUtils`.

## Why

The facades take the bean as `Object` and reach it by reflection. For a method without hints maddi takes a parameter
as modified, except when its type is immutable, and the JDK hints make `java.lang.Object`
`@ImmutableContainer(hc = true)`. So without these hints `BeanUtils.setProperty(bean, "n", "1")` left `bean`
unmodified, whatever its declared type (CodeLaser/maddi-mod#230, found in commons-configuration's
`BeanHelper.initBean`). The general default stays as it is: a hint for this library, not a wider rule for every
`Object` parameter.

## What the hints state

Hand-written from the 1.7.0 javadoc; there is no source run behind them.

- Modified: the bean of every `set*Property`, `copyProperty` and `populate`, and the destination (first argument) of
  `copyProperties`. They call the bean's setters.
- Not modified: the bean of every `get*Property`, `describe`, `cloneBean`, `isReadable`, `isWriteable` and
  `getProperty*` descriptor lookup; the source (second argument) of `copyProperties`; the value of `BeanUtils`'
  setters, which is converted before it is stored, and the map of `populate`. They call the bean's getters, which
  are taken as not modifying it.
- Left without a hint: the value of `PropertyUtils`' setters, which is stored in the bean as it is (the default for
  `Object` makes it unmodified), and the static
  state (`getDebug`, `setDebug`, `clearDescriptors`, the descriptor caches).

The instance API (`BeanUtilsBean`, `PropertyUtilsBean`, `ConvertUtils`, the `DynaBean` family) has no hints.

## Regenerating

`./gradlew :maddi-aapi-parser:compileAnalysisHints` in maddi-mod (`CompileAnalysisHints`, library
`libs/commonsbeanutils`). `TestLibraryObjectParameterModified` (maddi-modification-analyzer) is the check.
