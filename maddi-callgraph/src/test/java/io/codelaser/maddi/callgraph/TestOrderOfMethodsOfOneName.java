package io.codelaser.maddi.callgraph;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.codelaser.maddi.cst.api.info.Info;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.graph.G;
import io.codelaser.maddi.graph.ImmutableGraph;

/**
 * Constructors of one erased signature, told apart by {@code MethodInfo.identity()} (CodeLaser/maddi#281), are analysed
 * in the order of the source. By name alone, they came in the order of a set, which differs from run to run.
 */
public class TestOrderOfMethodsOfOneName extends CommonTest {

    @DisplayName("the analysis order of constructors of one name is that of the type")
    @Test
    public void test() {
        TypeInfo X = javaInspector.parse(ABX, "package a.b; class X { }");
        TypeInfo type = runtime.newTypeInfo(X.compilationUnit(), "Guard");
        type.builder().setTypeNature(runtime.typeNatureClass()).setParentClass(runtime.objectParameterizedType())
                .setAccess(runtime.accessPublic());
        G.Builder<Info> graph = new ImmutableGraph.Builder<>(Long::sum);
        for (int i = 0; i < 8; i++) {
            MethodInfo constructor = runtime.newConstructor(type);
            constructor.setIdentity("constructor " + i);
            constructor.builder().addParameter("p" + i, runtime.intParameterizedType());
            constructor.builder().setReturnType(runtime.parameterizedTypeReturnTypeOfConstructor())
                    .setMethodBody(runtime.emptyBlock()).setAccess(runtime.accessPublic()).commitParameters().commit();
            type.builder().addConstructor(constructor);
        }
        type.builder().commit();
        type.constructors().reversed().forEach(graph::addVertex);

        List<String> declared = IntStream.range(0, 8).mapToObj(i -> "p" + i).toList();
        G<Info> callGraph = graph.build();
        assertEquals(declared, parameters(new ComputeAnalysisOrder().go(callGraph)));
        assertEquals(declared, parameters(ComputeAnalysisOrder.waves(callGraph).stream()
                .flatMap(List::stream).flatMap(List::stream).toList()));
    }

    private static List<String> parameters(List<Info> order) {
        return order.stream().map(i -> ((MethodInfo) i).parameters().getFirst().name()).toList();
    }
}
