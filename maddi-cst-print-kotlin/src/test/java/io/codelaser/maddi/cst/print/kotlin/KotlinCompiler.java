package io.codelaser.maddi.cst.print.kotlin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

/**
 * kotlinc, loaded once and used for every snippet: a JVM of its own for each took 2 s, nearly all of it to start the
 * compiler, against 50 ms here. In a class loader that sees the JDK only, so that its libraries and the tests' do not
 * mix.
 */
final class KotlinCompiler {

    record Result(int exit, String output) {
    }

    private static KotlinCompiler instance;

    private final Object compiler;
    private final Method exec;

    private KotlinCompiler(String classPath) throws ReflectiveOperationException, MalformedURLException {
        // the compiler's application environment stays between two compilations
        System.setProperty("kotlin.environment.keepalive", "true");
        String[] entries = classPath.split(File.pathSeparator);
        URL[] urls = new URL[entries.length];
        for (int i = 0; i < entries.length; i++) urls[i] = Path.of(entries[i]).toUri().toURL();
        // never closed: it lives as long as the test JVM
        ClassLoader loader = new URLClassLoader("kotlinc", urls, ClassLoader.getPlatformClassLoader());
        Class<?> k2 = loader.loadClass("org.jetbrains.kotlin.cli.jvm.K2JVMCompiler");
        compiler = k2.getConstructor().newInstance();
        exec = k2.getMethod("exec", PrintStream.class, String[].class);
    }

    /** One compilation at a time. */
    static synchronized Result compile(String compilerClassPath, List<String> arguments) {
        try {
            if (instance == null) instance = new KotlinCompiler(compilerClassPath);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            Object exitCode;
            try (PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8)) {
                exitCode = instance.exec.invoke(instance.compiler, out, arguments.toArray(String[]::new));
            }
            int exit = (int) exitCode.getClass().getMethod("getCode").invoke(exitCode);
            return new Result(exit, bytes.toString(StandardCharsets.UTF_8));
        } catch (InvocationTargetException e) {
            throw new AssertionError("kotlinc failed", e.getCause());
        } catch (ReflectiveOperationException | MalformedURLException e) {
            throw new AssertionError("kotlinc did not run", e);
        }
    }
}
