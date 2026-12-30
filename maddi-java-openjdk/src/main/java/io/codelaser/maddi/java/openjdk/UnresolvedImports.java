package io.codelaser.maddi.java.openjdk;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.tools.javac.code.Kinds;
import com.sun.tools.javac.code.Symbol;
import com.sun.tools.javac.code.Type;
import com.sun.tools.javac.tree.JCTree;
import com.sun.tools.javac.tree.TreeScanner;

/**
 * What a simple name stands for when javac could not resolve its import (maddi#320).
 * <p>
 * For {@code import not.there.N;} the import itself has an error symbol that knows its full name. Since Java 27 a use of
 * {@code N} has that symbol too, and the scanner makes a stub type of it. Up to Java 26, javac does not enter an import
 * that failed: each use gets an error symbol of its own, that has only the simple name and no owner, and the compilation
 * unit was dropped for it. This finds the symbol of the import for those, so that the result does not depend on the
 * version of Java. A name without such an import (its package's, or an import on demand) stays unknown, as it is in 27.
 */
final class UnresolvedImports {
    private UnresolvedImports() {
    }

    /** From the symbol of a use to that of its import, for the units of an attributed task. Empty since Java 27. */
    static Map<Symbol.ClassSymbol, Symbol.ClassSymbol> symbolsOfUses(Iterable<? extends CompilationUnitTree> units) {
        Map<Symbol.ClassSymbol, Symbol.ClassSymbol> result = new IdentityHashMap<>();
        for (CompilationUnitTree unit : units) {
            Map<String, Symbol.ClassSymbol> imports = new HashMap<>();
            for (var tree : unit.getImports()) {
                if (tree instanceof JCTree.JCImport imp && !imp.staticImport
                    && imp.qualid.sym instanceof Symbol.ClassSymbol cs && isError(cs) && hasOwner(cs)) {
                    imports.put(cs.getSimpleName().toString(), cs);
                }
            }
            if (imports.isEmpty()) continue;
            new TreeScanner() {
                @Override
                public void visitIdent(JCTree.JCIdent ident) {
                    if (ident.sym instanceof Symbol.ClassSymbol cs && isError(cs) && !hasOwner(cs)) {
                        Symbol.ClassSymbol imported = imports.get(ident.name.toString());
                        if (imported != null) result.put(cs, imported);
                    }
                }

                // the accessors a record declares implicitly are not among its definitions, and have trees of their own
                @Override
                public void visitClassDef(JCTree.JCClassDecl classDecl) {
                    super.visitClassDef(classDecl);
                    if (classDecl.sym != null && classDecl.sym.isRecord()) {
                        for (Symbol.RecordComponent rc : classDecl.sym.getRecordComponents()) scan(rc.accessorMeth);
                    }
                }

                // 'N.M': an N that is not a type is taken for a package
                @Override
                public void visitSelect(JCTree.JCFieldAccess select) {
                    if (select.sym instanceof Symbol.ClassSymbol cs && isError(cs)
                        && cs.owner instanceof Symbol.PackageSymbol) {
                        Symbol.ClassSymbol member = member(select, imports);
                        if (member != null) result.put(cs, member);
                    }
                    super.visitSelect(select);
                }
            }.scan((JCTree) unit);
        }
        return result;
    }

    /* the symbol 'N.M' has in Java 27: a member type of the imported N; null when the first name is not an import's */
    private static Symbol.ClassSymbol member(JCTree.JCFieldAccess select, Map<String, Symbol.ClassSymbol> imports) {
        Symbol.ClassSymbol owner = switch (select.selected) {
            case JCTree.JCIdent ident when ident.sym instanceof Symbol.PackageSymbol ->
                    imports.get(ident.name.toString());
            case JCTree.JCFieldAccess inner when inner.sym instanceof Symbol.PackageSymbol -> member(inner, imports);
            default -> null;
        };
        return owner == null ? null
                : (Symbol.ClassSymbol) new Type.ErrorType(select.name, owner, Type.noType).tsym;
    }

    private static boolean isError(Symbol.ClassSymbol cs) {
        return cs.kind == Kinds.Kind.ERR || cs.type != null && cs.type.isErroneous();
    }

    private static boolean hasOwner(Symbol.ClassSymbol cs) {
        return cs.owner != null && cs.owner.kind != Kinds.Kind.NIL;
    }
}
