package io.codelaser.maddi.java.openjdk;

import java.util.*;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticListener;
import javax.tools.JavaFileObject;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.sun.tools.javac.api.ClientCodeWrapper;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.util.JCDiagnostic;

public class MaddiDiagnosticCollector implements DiagnosticListener<JavaFileObject> {
    private static final Logger LOGGER = LoggerFactory.getLogger(MaddiDiagnosticCollector.class);
    private final boolean ignoreErrors;

    public boolean ignoreErrors() {
        return ignoreErrors;
    }

    public MaddiDiagnosticCollector(boolean ignoreErrors) {
        this.ignoreErrors = ignoreErrors;
    }

    public enum DiagnosticKind {MISSING_CLASS, ERROR}

    /** @param syntaxError javac's lexer or parser reported it: the source text itself is wrong, whatever is on the
     *                    class path */
    public record MaddiDiagnostic(DiagnosticKind diagnosticKind,
                                  String msg,
                                  String path,
                                  long line,
                                  long col,
                                  boolean syntaxError) {
    }

    private final List<MaddiDiagnostic> diagnostics = new ArrayList<>();
    private final Set<String> missingTypes = new HashSet<>();

    public void reportMissingClassFile(Symbol.CompletionFailure completionFailure) {
        String msg = completionFailure.getLocalizedMessage();
        diagnostics.add(new MaddiDiagnostic(DiagnosticKind.MISSING_CLASS,
                msg, "?", 0, 0, false));
        if (missingTypes.add(msg)) {
            LOGGER.warn(msg);
        }
    }

    @Override
    public void report(Diagnostic<? extends JavaFileObject> diagnostic) {
        if (diagnostic.getKind() == Diagnostic.Kind.ERROR) {
            String msg = diagnostic.getMessage(Locale.ENGLISH);
            String path = diagnostic.getSource() != null
                    ? diagnostic.getSource().toUri().getPath() : null;
            if (msg.contains("class file for") && msg.contains("not found")) {
                // Missing classpath entry — log and continue
                diagnostics.add(new MaddiDiagnostic(
                        DiagnosticKind.MISSING_CLASS,
                        msg,
                        path,
                        diagnostic.getLineNumber(),
                        diagnostic.getColumnNumber(),
                        false
                ));
                return; // swallow — don't let it abort compilation
            }
            // other errors
            diagnostics.add(new MaddiDiagnostic(DiagnosticKind.ERROR, msg, path, diagnostic.getLineNumber(),
                    diagnostic.getColumnNumber(), isSyntaxError(diagnostic)));
        }
    }

    private static boolean isSyntaxError(Diagnostic<? extends JavaFileObject> diagnostic) {
        // javac hands its diagnostics to a listener in a wrapper
        Diagnostic<?> d = diagnostic instanceof ClientCodeWrapper.DiagnosticSourceUnwrapper wrapper ? wrapper.d
                : diagnostic;
        return d instanceof JCDiagnostic jcd && jcd.isFlagSet(JCDiagnostic.DiagnosticFlag.SYNTAX);
    }

    public boolean isHalt() {
        return !ignoreErrors
               && diagnostics.stream().anyMatch(md -> DiagnosticKind.ERROR == md.diagnosticKind);
    }

    public List<MaddiDiagnostic> diagnostics() {
        return diagnostics;
    }
}
