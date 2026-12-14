/*
 * maddi: a modification analyzer for duplication detection and immutability.
 * Copyright 2020-2026, CodeLaser BV, https://github.com/CodeLaser/maddi
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.codelaser.maddi.run.openjdkmain;

import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import org.apache.commons.cli.*;
import org.apache.commons.cli.help.HelpFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.fasterxml.jackson.databind.ObjectMapper;

import io.codelaser.maddi.cst.impl.runtime.LanguageConfigurationImpl;
import io.codelaser.maddi.inspection.api.resource.BuildFiles;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.BuildFilesCapture;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.run.config.AnalysisHintsConfiguration;
import io.codelaser.maddi.run.config.AnalysisHintsConfigurationImpl;
import io.codelaser.maddi.run.config.Configuration;
import io.codelaser.maddi.run.config.GeneralConfiguration;
import io.codelaser.maddi.run.config.ShippedAnalysisResults;
import io.codelaser.maddi.run.config.javac.ParseJavacList;
import io.codelaser.maddi.run.config.report.ExitCode;
import io.codelaser.maddi.run.config.util.JsonStreaming;

public class Main {
    private static final Logger LOGGER = LoggerFactory.getLogger(Main.class);

    public static final int EXIT_OK = ExitCode.OK;
    public static final int EXIT_INTERNAL_EXCEPTION = ExitCode.INTERNAL_EXCEPTION;
    public static final int EXIT_PARSER_ERROR = ExitCode.PARSER_ERROR;
    public static final int EXIT_INSPECTION_ERROR = ExitCode.INSPECTION_ERROR;
    public static final int EXIT_IO_EXCEPTION = ExitCode.IO_EXCEPTION;
    public static final int EXIT_ANALYZER_ERROR = ExitCode.ANALYZER_ERROR; // analyzer found errors
    // the run was handed Kotlin sources, which this analyzer reads as nothing at all; refusing beats reporting
    // success over a tree it only partly read (DetectKotlinSources). Kept in step with run.main.Main's copy.
    public static final int EXIT_KOTLIN_SOURCES = ExitCode.KOTLIN_SOURCES;
    public static final int EXIT_UNSUPPORTED_OPTION = ExitCode.UNSUPPORTED_OPTION;

    public static final String HELP = "help";

    public static final String JRE = "jre";
    public static final String QUIET = "quiet";
    public static final String PARALLEL = "parallel";
    public static final String SOURCE_ENCODING = "source-encoding";
    public static final String INCREMENTAL_ANALYSIS = "incremental-analysis";
    public static final String JDK_INTERNALS = "jdk-internals";
    public static final String WARN_NEAR_MISSES = "warn-near-misses";
    public static final String OWNERSHIP = "ownership";
    public static final String CLOSED_WORLD = "closed-world";
    // the configuration key (true/false, default true) and the command-line switch that turns it off
    public static final String TEST_IMPLEMENTATIONS = "test-implementations";
    public static final String NO_TEST_IMPLEMENTATIONS = "no-test-implementations";
    public static final String SKIP_KOTLIN_SOURCES = "skip-kotlin-sources";
    public static final String ANALYSIS_STEPS = "analysis-steps";

    public static final String AS_NONE = "none";
    public static final String AS_PREP = "prep";
    public static final String AS_MODIFICATION = "modification";
    public static final String AS_REWIRE_TESTS = "rewire-tests";

    public static final String ANALYSIS_RESULTS_DIR = "analysis-results-dir";
    public static final String TRANSLATE = "translate";
    public static final String TRANSLATE_OUTPUT = "translate-output";
    public static final String TRANSLATE_KOTLIN = "kotlin";
    // the declarations as for kotlin, each method body TODO("maddi:<id>"), the printer's own bodies in maddi-bodies.json
    public static final String TRANSLATE_KOTLIN_STUBS = "kotlin-stubs";
    public static final String TRANSLATE_CSHARP = "csharp";
    public static final String TRANSLATE_RUST = "rust";
    public static final String DEBUG = "debug";

    public static final String INPUT_CONFIGURATION = "input-configuration";
    // third way to obtain the input configuration: derive it from a build/javac log (see javac.ParseJavacList)
    public static final String COMPILE_LOG = "compile-log";
    public static final String EXTRA_JMOD = "extra-jmod";
    public static final String WRITE_INPUT_CONFIGURATION = "write-input-configuration";
    // the build files that shaped a configuration derived from a compile log: a server tells a stale one by them
    public static final String BUILD_FILES = "build-files";

    public static final String SOURCE = "source";
    public static final String TEST_SOURCE = "test-source";
    public static final String SOURCE_PACKAGES = "source-packages";
    public static final String TEST_SOURCE_PACKAGES = "test-source-packages";

    public static final String JMOD = "jmod"; // java jdk modules
    public static final String CLASSPATH = "classpath"; // ~ compileClassPath in Gradle
    public static final String RUNTIME_CLASSPATH = "runtime-classpath";
    public static final String TEST_CLASSPATH = "test-classpath";
    public static final String TESTS_RUNTIME_CLASSPATH = "test-runtime-classpath";
    public static final String EXCLUDE_FROM_CLASSPATH = "exclude-from-classpath";

    public static final String DEPENDENCIES = "dependencies";

    // use case 1
    public static final String PRELOAD_ANALYSIS_RESULTS_DIRS = "preload-analysis-results-dirs";
    // use case 2
    public static final String ANALYSIS_RESULTS_TARGET_DIR = "analysis-results-target-dir";
    // use case 3
    public static final String UPDATED_HINTS_DIR = "updated-hints-dir";
    public static final String UPDATED_HINTS_PACKAGE = "updated-hints-package";
    public static final String HINTS_PACKAGES = "hints-packages";

    public static final String COMMA = ",";

    /** What {@code --help} calls this tool: the launcher is {@code bin/maddi} (see PUBLISHING.md). */
    public static final String PROGRAM_NAME = "maddi";

    /**
     * Turns a build/compile log into an {@link InputConfiguration}. The Java CLI reads the <b>javac</b>
     * invocations; the mixed CLI reads javac <i>and</i> kotlinc ones out of the same log, which is the only
     * part of the command line that cannot be shared between the two.
     */
    @FunctionalInterface
    public interface CompileLogParser {
        InputConfiguration parse(Path compileLog, List<String> extraJmods) throws IOException;
    }

    /** The Java CLI's: javac invocations only. */
    public static final CompileLogParser JAVAC_COMPILE_LOG = (log, jmods) -> new ParseJavacList().parse(log, jmods);

    /**
     * ⚠ One table, in {@link ExitCode}. This used to be a private copy in each runner's {@code Main} that
     * <b>threw</b> on a code it did not know — so a code added in one runner turned into an
     * {@code UnsupportedOperationException} in another, at the moment it was trying to report a failure.
     */
    public static String exitMessage(int exitValue) {
        return ExitCode.message(exitValue);
    }

    public static void main(String[] args) {
        try {
            int exitValue = execute(args);
            if (exitValue != EXIT_OK) {
                LOGGER.error(exitMessage(exitValue));
                System.exit(exitValue);
            }
        } catch (ParseException parseException) {
            LOGGER.error("Parse exception: ", parseException);
            System.exit(EXIT_INTERNAL_EXCEPTION);
        } catch (IOException ioException) {
            LOGGER.error("IOException: ", ioException);
            System.exit(EXIT_IO_EXCEPTION);
        }
    }

    public static int execute(String[] args) throws ParseException, IOException {
        CommandLineParser commandLineParser = new DefaultParser();
        Options options = createOptions();
        CommandLine cmd = commandLineParser.parse(options, args);
        Configuration configuration = parseConfiguration(cmd, options, PROGRAM_NAME, JAVAC_COMPILE_LOG);

        String writeInputConfiguration = cmd.getOptionValue(WRITE_INPUT_CONFIGURATION);
        if (writeInputConfiguration != null) {
            File file = new File(writeInputConfiguration);
            LOGGER.info("Writing input configuration to {} and exiting (no analysis)", file);
            JsonStreaming.objectMapper().writerWithDefaultPrettyPrinter()
                    .writeValue(file, withBuildFiles(cmd, configuration.inputConfiguration()));
            return EXIT_OK;
        }

        // the following will be output if the CONFIGURATION logger is active!
        LOGGER.debug("Configuration:\n{}", configuration);
        RunAnalyzer runAnalyzer = new RunAnalyzer(configuration);
        runAnalyzer.run();
        if (!configuration.generalConfiguration().quiet()) {
            runAnalyzer.printSummaries();
        }
        return runAnalyzer.exitValue();
    }


    /**
     * The whole option surface of the Java CLI. ⭐ Public because the <b>mixed</b> CLI
     * ({@code maddi-run-kotlin}'s {@code Main}) builds its command line from exactly this object: "one entry
     * point" (the Kotlin bundle is a strict superset of the Java one) is a property of a SHARED option set, not
     * of two lists that happen to agree today. {@code TestOneEntryPoint} asserts they never drift.
     */
    public static Options createOptions() {
        Options options = new Options();
        options.addOption("h", HELP, false, "Print help.");
        addGeneralConfigurationOptions(options);
        addInputConfigurationOptions(options);
        addAnalysisHintsConfigurationOptions(options);
        return options;
    }

    /**
     * @param programName     what {@code --help} calls the tool; the mixed CLI is a different launcher.
     * @param compileLogParser how {@code --compile-log} becomes an {@link InputConfiguration}: javac invocations
     *                        only here, javac <i>and</i> kotlinc ones in the mixed CLI.
     */
    public static Configuration parseConfiguration(CommandLine cmd, Options options, String programName,
                                                   CompileLogParser compileLogParser) throws IOException {
        if (cmd.hasOption(HELP)) {
            HelpFormatter formatter = HelpFormatter.builder().get();
            //formatter.setWidth(128);
            formatter.printHelp(programName, "", options, "", true);
            System.exit(EXIT_OK);
        }
        Configuration.Builder builder = new Configuration.Builder();

        GeneralConfiguration generalConfiguration = parseGeneralConfiguration(cmd);
        builder.setGeneralConfiguration(generalConfiguration);

        InputConfiguration inputConfiguration = parseInputConfiguration(cmd, compileLogParser);
        builder.setInputConfiguration(inputConfiguration);

        AnalysisHintsConfiguration analysisHintsConfiguration = parseAnalysisHintsConfiguration(cmd);
        builder.setAnalysisHintsConfiguration(analysisHintsConfiguration);

        builder.setLanguageConfiguration(new LanguageConfigurationImpl(true));

        return builder.build();
    }

    public static Configuration fromPropertyMap(Map<String, String> kvMap) {
        Configuration.Builder builder = new Configuration.Builder();

        GeneralConfiguration generalConfiguration = generalConfiguration(kvMap);
        builder.setGeneralConfiguration(generalConfiguration);
        builder.setInputConfiguration(inputConfiguration(kvMap));
        builder.setAnalysisHintsConfiguration(analysisHintsConfiguration(kvMap));

        builder.setLanguageConfiguration(new LanguageConfigurationImpl(true));

        return builder.build();
    }

    /* ******* general configuration ******** */

    private static void addGeneralConfigurationOptions(Options options) {
        options.addOption(Option.builder().longOpt(ANALYSIS_STEPS).hasArg().argName("STEPS")
                .desc("""
                        Provide an alternative list of analysis steps, separated by comma, or with multiple values \
                        of this property. Choose from:
                         - 'none': must be present as the only one.
                         - 'prep' runs the prep-analyzer:
                              hidden content types, hidden content selector,
                              variable data, part of construction, final fields,
                              analysis order
                         - 'analysis-order' implies prep, and prints out the order
                         - 'modification' runs
                              linked variables, static assignments,
                              fluent, identity,
                              modification, independence, immutability.
                        """).get());
        options.addOption(Option.builder().longOpt(ANALYSIS_RESULTS_DIR).hasArg().argName("DIR")
                .desc("""
                        Directory to write results of analyzer.
                        """).get());
        options.addOption(Option.builder().longOpt(TRANSLATE).hasArg().argName("LANGUAGE")
                .desc("Translate the main sources to '" + TRANSLATE_KOTLIN + "', '" + TRANSLATE_CSHARP + "' or '"
                      + TRANSLATE_RUST + "' (experimental), into --" + TRANSLATE_OUTPUT + "; '" + TRANSLATE_KOTLIN_STUBS
                      + "' is Kotlin with each method body a TODO stub for another translator (an LLM) to write, the "
                      + "stubs described in maddi-bodies.json. Runs the modification analysis with nullability unless "
                      + "--" + ANALYSIS_STEPS + " says otherwise; with --" + ANALYSIS_STEPS + " " + AS_NONE
                      + " the translation has no facts.").get());
        options.addOption(Option.builder().longOpt(TRANSLATE_OUTPUT).hasArg().argName("DIR")
                .desc("""
                        Directory to write the translation to: a source tree by package, and for C# a \
                        Translated.csproj that builds it.
                        """).get());
        options.addOption(Option.builder("d").longOpt(DEBUG).hasArg().argName("TARGETS")
                .desc("""
                        Debug targets. Choose from: X Y Z
                        """).get());
        options.addOption("i", INCREMENTAL_ANALYSIS, false, "Incremental analysis mode.");
        options.addOption("p", PARALLEL, false, "Parallelize as much as possible.");
        options.addOption("q", QUIET, false, "Silent mode. Do not write warnings, errors, etc. to stdout.");
        options.addOption(null, JDK_INTERNALS, false, "We're working with JDK internals: load jdk.internal.*/sun.* "
                + "types, and open the JDK modules to javac (add-exports every non-exported package, bypass ct.sym, "
                + "avoid system-module package clashes). Needed to parse the JDK's own sources.");
        options.addOption(null, SKIP_KOTLIN_SOURCES, false, "Analyze the Java sources of a project that also "
                + "holds Kotlin, accepting an incomplete result. Without it, a run that meets a .kt file refuses "
                + "(exit " + EXIT_KOTLIN_SOURCES + ") rather than skipping it silently.");
        options.addOption(null, WARN_NEAR_MISSES, false, "Emit advisory warnings for types/methods that narrowly "
                + "miss a property (e.g. would be @Container but for a single modifying parameter). Off by default.");
        options.addOption(null, OWNERSHIP, false, "Run the ownership pass: @Fresh methods, @Borrowed parameters, "
                + "@Owned fields (road-to-immutability §055). Off by default.");
        options.addOption(null, CLOSED_WORLD, false, "With --" + OWNERSHIP + ": the sources are an application, no code "
                + "outside them calls their public methods, so a parameter every caller hands over may be @Owned. "
                + "Off by default: a library's public methods have callers maddi cannot see.");
        options.addOption(null, NO_TEST_IMPLEMENTATIONS, false, "Leave the implementations in test source sets out "
                + "of a main method's union of implementations. By default they count, as any other implementation.");
    }

    public static GeneralConfiguration generalConfiguration(Map<String, String> kvMap) {
        GeneralConfiguration.Builder builder = new GeneralConfiguration.Builder();
        setBooleanProperty(kvMap, QUIET, builder::setQuiet);
        setBooleanProperty(kvMap, PARALLEL, builder::setParallel);
        setBooleanProperty(kvMap, INCREMENTAL_ANALYSIS, builder::setIncrementalAnalysis);
        setBooleanProperty(kvMap, JDK_INTERNALS, builder::setJdkInternals);
        setBooleanProperty(kvMap, WARN_NEAR_MISSES, builder::setWarnNearMisses);
        setBooleanProperty(kvMap, OWNERSHIP, builder::setOwnership);
        setBooleanProperty(kvMap, CLOSED_WORLD, builder::setClosedWorld);
        setBooleanProperty(kvMap, TEST_IMPLEMENTATIONS, builder::setTestImplementationsCount);
        setBooleanProperty(kvMap, SKIP_KOTLIN_SOURCES, builder::setSkipKotlinSources);
        setSplitStringProperty(kvMap, COMMA, DEBUG, builder::addDebugTargets);
        setSplitStringProperty(kvMap, COMMA, ANALYSIS_STEPS, builder::addAnalysisSteps);
        setStringProperty(kvMap, ANALYSIS_RESULTS_DIR, builder::setAnalysisResultsDir);
        setStringProperty(kvMap, TRANSLATE, builder::setTranslate);
        setStringProperty(kvMap, TRANSLATE_OUTPUT, builder::setTranslateOutput);
        return builder.build();
    }

    static GeneralConfiguration parseGeneralConfiguration(CommandLine cmd) {
        GeneralConfiguration.Builder builder = new GeneralConfiguration.Builder();

        builder.setParallel(cmd.hasOption(PARALLEL));
        builder.setQuiet(cmd.hasOption(QUIET));
        builder.setIncrementalAnalysis(cmd.hasOption(INCREMENTAL_ANALYSIS));
        builder.setJdkInternals(cmd.hasOption(JDK_INTERNALS));
        builder.setWarnNearMisses(cmd.hasOption(WARN_NEAR_MISSES));
        builder.setOwnership(cmd.hasOption(OWNERSHIP));
        builder.setClosedWorld(cmd.hasOption(CLOSED_WORLD));
        builder.setTestImplementationsCount(!cmd.hasOption(NO_TEST_IMPLEMENTATIONS));
        builder.setSkipKotlinSources(cmd.hasOption(SKIP_KOTLIN_SOURCES));

        String[] analysisSteps = cmd.getOptionValues(ANALYSIS_STEPS);
        splitAndAdd(analysisSteps, COMMA, builder::addAnalysisSteps);

        String[] debugTargets = cmd.getOptionValues(DEBUG);
        splitAndAdd(debugTargets, COMMA, builder::addDebugTargets);

        builder.setAnalysisResultsDir(cmd.getOptionValue(ANALYSIS_RESULTS_DIR));
        builder.setTranslate(cmd.getOptionValue(TRANSLATE));
        builder.setTranslateOutput(cmd.getOptionValue(TRANSLATE_OUTPUT));

        return builder.build();
    }

    /* ******* input configuration ******** */

    private static void addInputConfigurationOptions(Options options) {
        options.addOption(Option.builder().longOpt(INPUT_CONFIGURATION).hasArg().argName("FILE")
                .desc("Directly specify the input configuration file").get());

        options.addOption(Option.builder().longOpt(COMPILE_LOG).hasArg().argName("FILE")
                .desc("Derive the input configuration from a build/javac log (raw 'javac ...', Gradle " +
                      "'Compiler arguments: ...' or Maven '[DEBUG] -d ...' markers; .gz accepted). A third way to " +
                      "obtain the input configuration, next to --" + INPUT_CONFIGURATION + " and the explicit --" +
                      SOURCE + "/--" + CLASSPATH + " options.").get());
        options.addOption(Option.builder().longOpt(EXTRA_JMOD).hasArg().argName("JMOD")
                .desc("Extra Java module(s) (e.g. java.sql) to add to the classpath closure when deriving the input " +
                      "configuration from --" + COMPILE_LOG + ". Repeatable.").get());
        options.addOption(Option.builder().longOpt(WRITE_INPUT_CONFIGURATION).hasArg().argName("FILE")
                .desc("Write the (derived) input configuration to FILE as JSON and exit, without running the " +
                      "analysis. Combine with --" + COMPILE_LOG + " to capture a project's configuration for later " +
                      "runs via --" + INPUT_CONFIGURATION + ".").get());
        options.addOption(Option.builder().longOpt(BUILD_FILES).hasArg().argName("GLOB")
                .desc("With --" + COMPILE_LOG + " and --" + WRITE_INPUT_CONFIGURATION + ": a glob, relative to the " +
                      "working directory, of the build files that shaped the log (e.g. '**/build.gradle.kts'). " +
                      "Repeatable. Their SHA-256 at capture time go into the configuration's \"buildFiles\", so " +
                      "that a server can tell when it has gone stale; without the option nothing is declared " +
                      "(\"none\"). The module-info.java of each source directory is always watched.").get());

        options.addOption(Option.builder().longOpt(JRE).hasArg().argName("DIR")
                .desc("Provide an alternative location for the Java Runtime Environment (JRE). " +
                      "If absent, the JRE from the analyzer is used: '" + System.getProperty("java.home") + "'.").get());
        options.addOption(Option.builder().longOpt(SOURCE_ENCODING).hasArg().argName("ENCODING")
                .desc("Alternative source encoding. Default is UTF-8").get());

        options.addOption(Option.builder("s").longOpt(SOURCE).hasArg().argName("DIRS")
                .desc("Add a directory where the source files can be found. Use the Java path separator '" +
                      File.pathSeparator + "' to separate directories, " +
                      "or use this options multiple times. Default, when this option is absent, is '"
                      + InputConfigurationImpl.MAVEN_MAIN + "'.").get());

        options.addOption(Option.builder().longOpt(TEST_SOURCE).hasArg().argName("DIRS")
                .desc("Add a directory where the test source files can be found. Use the Java path separator '" +
                      File.pathSeparator + "' to separate directories, " +
                      "or use this options multiple times. Default, when this option is absent, is '"
                      + InputConfigurationImpl.MAVEN_TEST + "'.").get());

        options.addOption(Option.builder("cp").longOpt(CLASSPATH).hasArg().argName("CLASSPATH")
                .desc("Add classpath components, separated by the Java path separator '"
                      + File.pathSeparator + "'.").get());

        options.addOption(Option.builder("jm").longOpt(JMOD).hasArg().argName("JMOD")
                .desc("Add java modules (in the form java.xml, jdk.jcmd) to the class path. Separate by '"
                      + File.pathSeparator + "'. Default, when this option is absent, is '"
                      + Arrays.toString(InputConfigurationImpl.DEFAULT_MODULES) + "'.").get());

        options.addOption(Option.builder().longOpt(SOURCE_PACKAGES).hasArg().argName("PACKAGES")
                .desc("LEGACY, avoid: restrict the sources parsed to the paths" +
                      " specified in the argument. Use ',' to separate paths, or use this option multiple times." +
                      " Use a dot at the end of a package name to accept sub-packages." +
                      " Dates from the hand-written parser and is fatal on modular projects;" +
                      " see SourceSet.restrictToPackages().").get());

        options.addOption(Option.builder().longOpt(TEST_SOURCE_PACKAGES).hasArg().argName("PACKAGES")
                .desc("LEGACY, avoid: as --" + SOURCE_PACKAGES + ", for test sources.").get());

        // CodeLaser/maddi#201: read from a key-value configuration, but not accepted on the command line
        options.addOption(Option.builder().longOpt(TEST_CLASSPATH).hasArg().argName("CLASSPATH")
                .desc("Add classpath components for the test sources only, separated by the Java path separator '"
                      + File.pathSeparator + "'.").get());
        options.addOption(Option.builder().longOpt(TESTS_RUNTIME_CLASSPATH).hasArg().argName("CLASSPATH")
                .desc("Add runtime-only classpath components for the test sources, separated by the Java path"
                      + " separator '" + File.pathSeparator + "'.").get());

        options.addOption(Option.builder().longOpt(EXCLUDE_FROM_CLASSPATH).hasArg().argName("PATH")
                .desc("Jar names to be excluded from the classpath, to give priority to others").get());
    }

    private static InputConfiguration inputConfiguration(Map<String, String> kvMap) {
        String dependencies = kvMap.getOrDefault(DEPENDENCIES, "");
        String excludeFromClasspath = kvMap.getOrDefault(EXCLUDE_FROM_CLASSPATH, "");

        LOGGER.info("Building input configuration, dependencies are {}, exclude is {}", dependencies, excludeFromClasspath);

        InputConfigurationImpl.Builder builder = new InputConfigurationImpl.Builder();
        setStringProperty(kvMap, JRE, builder::setAlternativeJREDirectory);
        setStringProperty(kvMap, SOURCE_ENCODING, builder::setSourceEncoding);

        setSplitStringProperty(kvMap, File.pathSeparator, SOURCE, builder::addSources);
        setSplitStringProperty(kvMap, File.pathSeparator, TEST_SOURCE, builder::addTestSources);
        setSplitStringProperty(kvMap, ",", SOURCE_PACKAGES, builder::addRestrictSourceToPackages);
        setSplitStringProperty(kvMap, ",", TEST_SOURCE_PACKAGES, builder::addRestrictTestSourceToPackages);

        setSplitStringProperty(kvMap, File.pathSeparator, CLASSPATH, builder::addClassPath);
        setSplitStringProperty(kvMap, File.pathSeparator, JMOD, builder::addJmodToClassPath);
        setSplitStringProperty(kvMap, File.pathSeparator, TEST_CLASSPATH, builder::addTestClassPath);
        setSplitStringProperty(kvMap, File.pathSeparator, RUNTIME_CLASSPATH, builder::addRuntimeClassPath);
        setSplitStringProperty(kvMap, File.pathSeparator, TESTS_RUNTIME_CLASSPATH, builder::addTestRuntimeClassPath);

        return builder.build();
    }

    /**
     * The explicit options that only the {@code --source}/{@code --classpath} route reads. ⚠ Given alongside
     * {@code --input-configuration} or {@code --compile-log} they are accepted and dropped — the same shape of
     * bug that {@code --jre} had (see {@link #withStatedJre}), which is why they are at least named now rather
     * than silently ignored. {@code --jre} itself is NOT in this list: it is applied on all three routes.
     */
    private static final List<String> EXPLICIT_ROUTE_ONLY = List.of(SOURCE, TEST_SOURCE, CLASSPATH, JMOD,
            SOURCE_PACKAGES, TEST_SOURCE_PACKAGES, SOURCE_ENCODING, TEST_CLASSPATH, TESTS_RUNTIME_CLASSPATH);

    private static void warnAboutIgnoredOptions(CommandLine cmd, String route) {
        List<String> ignored = EXPLICIT_ROUTE_ONLY.stream().filter(cmd::hasOption).map(o -> "--" + o).toList();
        if (!ignored.isEmpty()) {
            LOGGER.warn("{} supplies the whole input configuration, so {} {} ignored", route, ignored,
                    ignored.size() == 1 ? "is" : "are");
        }
    }

    // package-private for TestTestSourceOptions
    static InputConfiguration parseInputConfiguration(CommandLine cmd, CompileLogParser compileLogParser)
            throws IOException {
        String inputConfigurationFile = cmd.getOptionValue(INPUT_CONFIGURATION);
        if (inputConfigurationFile != null) {
            ObjectMapper objectMapper = JsonStreaming.objectMapper();
            File file = new File(inputConfigurationFile);
            LOGGER.info("Reading inputConfiguration from file {}", inputConfigurationFile);
            warnAboutIgnoredOptions(cmd, "--" + INPUT_CONFIGURATION);
            return withStatedJre(cmd, objectMapper.readValue(file, InputConfigurationImpl.class));
        }
        String compileLog = cmd.getOptionValue(COMPILE_LOG);
        if (compileLog != null) {
            String[] extraJmods = cmd.getOptionValues(EXTRA_JMOD);
            List<String> extraJmodList = extraJmods == null ? List.of() : Arrays.asList(extraJmods);
            LOGGER.info("Deriving inputConfiguration from compile log {} (extra jmods {})", compileLog, extraJmodList);
            warnAboutIgnoredOptions(cmd, "--" + COMPILE_LOG);
            return withStatedJre(cmd, compileLogParser.parse(Path.of(compileLog), extraJmodList));
        }
        InputConfigurationImpl.Builder builder = new InputConfigurationImpl.Builder();

        String alternativeJREDirectory = cmd.getOptionValue(JRE);
        builder.setAlternativeJREDirectory(alternativeJREDirectory);

        String sourceEncoding = cmd.getOptionValue(SOURCE_ENCODING);
        builder.setSourceEncoding(sourceEncoding);

        String[] sources = cmd.getOptionValues(SOURCE);
        splitAndAdd(sources, File.pathSeparator, builder::addSources);

        String[] testSources = cmd.getOptionValues(TEST_SOURCE);
        splitAndAdd(testSources, File.pathSeparator, builder::addTestSources);

        String[] classPaths = cmd.getOptionValues(CLASSPATH);
        splitAndAdd(classPaths, File.pathSeparator, builder::addClassPath);

        String[] jmods = cmd.getOptionValues(JMOD);
        splitAndAdd(jmods, File.pathSeparator, builder::addJmodToClassPath);

        splitAndAdd(cmd.getOptionValues(TEST_CLASSPATH), File.pathSeparator, builder::addTestClassPath);
        splitAndAdd(cmd.getOptionValues(TESTS_RUNTIME_CLASSPATH), File.pathSeparator, builder::addTestRuntimeClassPath);

        String[] restrictSourceToPackages = cmd.getOptionValues(SOURCE_PACKAGES);
        splitAndAdd(restrictSourceToPackages, COMMA, builder::addRestrictSourceToPackages);

        String[] restrictTestSourceToPackages = cmd.getOptionValues(TEST_SOURCE_PACKAGES);
        splitAndAdd(restrictTestSourceToPackages, COMMA, builder::addRestrictTestSourceToPackages);

        return builder.build();
    }

    /**
     * Applies {@code --jre} to a configuration that came from a file or a compile log.
     *
     * <p>⛔ <b>IT WAS ACCEPTED AND SILENTLY DROPPED ON BOTH ROUTES.</b> Only the explicit
     * {@code --source}/{@code --classpath} route read it; the other two returned before reaching that line. A
     * compile log is where it matters most: an invocation with {@code -source N} and no {@code --release} states
     * no platform, so the parse runs on the analyzer's own JDK. Measured on Apache Ignite (2026-09-14): built on
     * JDK 17, parsed on 26, {@code Thread.stop()} gone, 6 units failed and the whole parse was refused. Naming the
     * build's JDK is the fix; {@code --release 17} is not, because javac forbids {@code --add-exports} of
     * system-module packages under {@code --release} and the corpus needs {@code java.base/jdk.internal.misc}.
     *
     * <p>A stated {@code --jre} wins over whatever the file or the log carried: it is the more specific
     * instruction, and it also wins over {@code sourceRelease} at parse time (see
     * {@link InputConfiguration#sourceRelease()}).
     */
    /**
     * A configuration derived from a compile log declares its build files, hashed now: the globs of --build-files,
     * else nothing ("none"). Any other configuration is written as it was read.
     * <p>
     * Every driver that writes {@code --write-input-configuration} calls this, the mixed Java+Kotlin CLI included;
     * a driver that wrote {@code inputConfiguration()} directly would accept {@code --build-files} and drop it.
     */
    public static InputConfiguration withBuildFiles(CommandLine cmd, InputConfiguration ic) {
        if (cmd.getOptionValue(COMPILE_LOG) == null) return ic;
        String[] globs = cmd.getOptionValues(BUILD_FILES);
        Path root = ic.workingDirectory() == null ? Path.of(".") : ic.workingDirectory();
        return ic.withBuildFiles(globs == null || globs.length == 0
                ? BuildFilesCapture.none(root, ic)
                : BuildFilesCapture.capture(BuildFiles.COMPILE_LOG, root, List.of(globs), List.of(), ic));
    }

    private static InputConfiguration withStatedJre(CommandLine cmd, InputConfiguration ic) {
        String jre = cmd.getOptionValue(JRE);
        if (jre == null || jre.isBlank()) return ic;
        LOGGER.info("Parsing against the JRE stated by --{}: {} (was {})", JRE, jre,
                ic.alternativeJREDirectory() == null ? "the analyzer's own JDK" : ic.alternativeJREDirectory());
        return new InputConfigurationImpl(ic.workingDirectory(), ic.sourceSets(), ic.classPathParts(),
                Path.of(jre), ic.sourceRelease(), ic.buildFiles());
    }

    /* ******* AnalysisHints configuration ******** */

    /*
    Use cases.
    1: normal reading of analysis results files: specify PRELOAD_ANALYSIS_RESULTS_DIRS directories
         = normal parsing, with analysis hints files for libraries and partial results for sources.
         When in incremental mode, the analysis results files containing source packages may be updated.
         The first directory is chosen to write new analysis results files.
    2: compiling analysis hints -> analysis results: write packages HINTS_PACKAGES from the source path
         in to WRITE_PRELOAD_ANALYSIS_RESULTS_DIRS_DIR. The source path may contain analysis hints classes, and regular classes.
         = running the shallow analyzer to prepare libraries for use by maddi
    3: writing analysis hints skeletons: use WRITE_ANNOTATED_API_DIR as the target directory for the skeletons.
        WRITE_HINTS_PACKAGES contains the classes for which a skeleton will be generated.
        WRITE_UPDATED_HINTS_PACKAGE contains the package to write to.
         = running the composer


    Apply use case 3 to generate the analysis hints files for a library.
    Edit them, then apply use case 2 to compile the edited analysis hints files into analysis results files for use in a project.
    */

    private static void addAnalysisHintsConfigurationOptions(Options options) {
        // ⛔ NO short form. It used to be "-s", which --source already had: commons-cli keys the short map by
        // the letter, so the later registration won and `maddi -s src` bound the SOURCE directory to the
        // analysis-hints option instead. Measured 2026-09-21: "Running prep analyzer on 0 types", exit 0 — a
        // run that analyzed nothing and called it success, and --source was not even listed in --help.
        options.addOption(Option.builder().longOpt(PRELOAD_ANALYSIS_RESULTS_DIRS).hasArg().argName("DIRS")
                .desc("Add a directory where the analyzed analysis hints files can be found." +
                      " Use the Java path separator '" + File.pathSeparator + "' to separate directories, " +
                      "or use this options multiple times. Without it, an analysis run loads the JDK and library" +
                      " results shipped with maddi; '" + PRELOAD_DEFAULT + "' names them in a list, '" + PRELOAD_NONE + "' loads nothing.").get());

        options.addOption(Option.builder().longOpt(ANALYSIS_RESULTS_TARGET_DIR).hasArg().argName("DIR")
                .desc("Where to write analyzed AnalysisHints files.").get());

        options.addOption(Option.builder().longOpt(UPDATED_HINTS_DIR).hasArg().argName("DIR")
                .desc("Where to write AnalysisHints skeleton files, extracted from sources.").get());

        options.addOption(Option.builder().longOpt(UPDATED_HINTS_PACKAGE).hasArg().argName("PACKAGE")
                .desc("Which package to write the AnalysisHints skeleton files to").get());

        options.addOption(Option.builder().longOpt(HINTS_PACKAGES).hasArg().argName("PACKAGES")
                .desc("Create analysis hints skeletons from the following packages of the source.").get());

    }

    public static AnalysisHintsConfiguration analysisHintsConfiguration(Map<String, String> kvMap) {
        AnalysisHintsConfigurationImpl.Builder builder = new AnalysisHintsConfigurationImpl.Builder();

        setSplitStringProperty(kvMap, ",", PRELOAD_ANALYSIS_RESULTS_DIRS, builder::addPreloadAnalysisResultsDirs);

        setStringProperty(kvMap, ANALYSIS_RESULTS_TARGET_DIR, builder::setAnalysisResultsTargetDir);
        setStringProperty(kvMap, UPDATED_HINTS_DIR, builder::setUpdatedHintsDir);
        setStringProperty(kvMap, UPDATED_HINTS_PACKAGE, builder::setUpdatedHintsPackage);

        setSplitStringProperty(kvMap, COMMA, HINTS_PACKAGES, builder::addHintsPackages);

        return builder.build();
    }

    /** The value of {@code --preload-analysis-results-dirs} that loads nothing, not even the shipped results. */
    public static final String PRELOAD_NONE = ShippedAnalysisResults.NONE;

    /** In {@code --preload-analysis-results-dirs}, the shipped results: {@code default,my/results} adds to them. */
    public static final String PRELOAD_DEFAULT = ShippedAnalysisResults.DEFAULT;

    /** The analysis results maddi ships; see {@link ShippedAnalysisResults}, which holds the rule. */
    public static final List<String> SHIPPED_ANALYSIS_RESULTS = ShippedAnalysisResults.RESOURCES;

    static AnalysisHintsConfiguration parseAnalysisHintsConfiguration(CommandLine cmd) {
        AnalysisHintsConfigurationImpl.Builder builder = new AnalysisHintsConfigurationImpl.Builder();

        String[] analyzedDirs = cmd.getOptionValues(PRELOAD_ANALYSIS_RESULTS_DIRS);
        List<String> stated = new ArrayList<>();
        splitAndAdd(analyzedDirs, ",", stated::add);
        boolean producesHints = cmd.hasOption(ANALYSIS_RESULTS_TARGET_DIR) || cmd.hasOption(UPDATED_HINTS_DIR);
        ShippedAnalysisResults.resolve(stated, producesHints, Main.class).forEach(builder::addPreloadAnalysisResultsDirs);

        String writeAnalyzedDir = cmd.getOptionValue(ANALYSIS_RESULTS_TARGET_DIR);
        builder.setAnalysisResultsTargetDir(writeAnalyzedDir);

        String writeDir = cmd.getOptionValue(UPDATED_HINTS_DIR);
        builder.setUpdatedHintsDir(writeDir);

        String targetPackage = cmd.getOptionValue(UPDATED_HINTS_PACKAGE);
        builder.setUpdatedHintsPackage(targetPackage);

        String[] writePackages = cmd.getOptionValues(HINTS_PACKAGES);
        splitAndAdd(writePackages, COMMA, builder::addHintsPackages);
        return builder.build();
    }

    // *************************************** */
    private static final String DO_NOT_SPLIT = "__DO_NOT_SPLIT__";

    private static void splitAndAdd(String[] strings, String separator, Consumer<String> adder) {
        if (strings != null) {
            for (String string : strings) {
                String s = string.replace("::", DO_NOT_SPLIT);
                String[] parts = s.split(separator);
                for (String part : parts) {
                    if (part != null && !part.trim().isEmpty()) {
                        adder.accept(part.replace(DO_NOT_SPLIT, ":"));
                    }
                }
            }
        }
    }

    static void setStringProperty(Map<String, String> properties, String key, Consumer<String> consumer) {
        String value = properties.get(key);
        if (value != null) {
            String trim = value.trim();
            if (!trim.isEmpty()) consumer.accept(trim);
        }
    }

    public static void setSplitStringProperty(Map<String, String> properties, String separator, String key, Consumer<String> consumer) {
        String value = properties.get(key);
        if (value != null) {
            String[] parts = value.split(separator);
            for (String part : parts) {
                if (part != null && !part.trim().isEmpty()) {
                    consumer.accept(part);
                }
            }
        }
    }

    public static void setBooleanProperty(Map<String, String> properties, String key, Consumer<Boolean> consumer) {
        String value = properties.get(key);
        if (value != null) {
            consumer.accept(Boolean.parseBoolean(value.trim()));
        }
    }

}
