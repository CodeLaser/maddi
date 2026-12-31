package io.codelaser.maddi.inspection.openjdk;

import static io.codelaser.maddi.inspection.api.integration.JavaInspector.InvalidationState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.codelaser.maddi.cst.api.analysis.Codec;
import io.codelaser.maddi.cst.api.analysis.Property;
import io.codelaser.maddi.cst.api.analysis.Value;
import io.codelaser.maddi.cst.api.element.SourceSet;
import io.codelaser.maddi.cst.api.expression.ConstructorCall;
import io.codelaser.maddi.cst.api.info.InfoMapView;
import io.codelaser.maddi.cst.api.info.MethodInfo;
import io.codelaser.maddi.cst.api.info.TypeInfo;
import io.codelaser.maddi.cst.api.statement.ReturnStatement;
import io.codelaser.maddi.cst.impl.analysis.PropertyImpl;
import io.codelaser.maddi.inspection.api.integration.JavaInspector;
import io.codelaser.maddi.inspection.api.resource.InputConfiguration;
import io.codelaser.maddi.inspection.resource.InputConfigurationImpl;
import io.codelaser.maddi.inspection.resource.SourceSetImpl;

/**
 * The primary types are copied on several threads. The analysis data of one names a method of an anonymous class in
 * another, while that class is being copied: the copy it gets must be finished. Here the copying of the anonymous class
 * stops halfway until the other thread has had the time to ask. On a machine with one processor there is no other
 * thread; the latches then time out, and the test says nothing.
 */
public class TestRewireInBodyOnTwoThreads {
    @TempDir
    Path root;

    /* analysis data that runs something when it is copied */
    private record OnRewire(UnaryOperator<InfoMapView> action) implements Value {
        @Override
        public Codec.EncodedValue encode(Codec codec, Codec.Context context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean isDefault() {
            return false;
        }

        @Override
        public Value rewire(InfoMapView infoMap) {
            action.apply(infoMap);
            return this;
        }
    }

    private static final Property ON_REWIRE = new PropertyImpl("testOnRewire", new OnRewire(m -> m), true);

    private void write(String name, String content) throws IOException {
        Files.createDirectories(root.resolve("a"));
        Files.writeString(root.resolve("a").resolve(name + ".java"), "package a;\n" + content);
    }

    private static boolean await(CountDownLatch latch, long millis) {
        try {
            return latch.await(millis, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    @DisplayName("another thread does not get the half-made copy of a method of an anonymous class")
    @Test
    public void test() throws IOException {
        write("Size", "public class Size { public int one() { return 1; } }\n");
        write("I", "public interface I { int m1(Size s); int m2(Size s); }\n");
        write("X", """
                public class X {
                    I make() {
                        return new I() {
                            public int m1(Size s) { return s.one(); }
                            public int m2(Size s) { return s.one(); }
                        };
                    }
                }
                """);
        write("Y", "public class Y { int y(Size s) { return s.one(); } }\n");
        SourceSet main = new SourceSetImpl.Builder().setName("main").setSourceDirectories(List.of(root))
                .setUri(root.toUri()).build();
        InputConfiguration configuration = new InputConfigurationImpl.Builder().addSourceSets(main)
                .addClassPath(InputConfigurationImpl.DEFAULT_MODULES).build();
        JavaInspector inspector = new JavaInspectorImpl(true, false);
        inspector.initialize(configuration);
        JavaInspector.ParseOptions.Builder options = new JavaInspector.ParseOptions.Builder().setFailFast(true)
                .setDetailedSources(true);
        var before = inspector.parse(Map.of(), options.build()).parseResult();
        TypeInfo anonymous = ((ConstructorCall) ((ReturnStatement) before.findType("a.X").findUniqueMethod("make", 0)
                .methodBody().statements().getFirst()).expression()).anonymousClass();
        MethodInfo m2 = anonymous.findUniqueMethod("m2", 1);

        CountDownLatch halfway = new CountDownLatch(1);
        CountDownLatch asked = new CountDownLatch(1);
        boolean[] finished = new boolean[1];
        // m1 is copied before m2
        anonymous.findUniqueMethod("m1", 1).analysis().set(ON_REWIRE, new OnRewire(infoMap -> {
            halfway.countDown();
            await(asked, 500); // times out when the other thread waits for this one, as it should
            return infoMap;
        }));
        before.findType("a.Y").findUniqueMethod("y", 1).analysis().set(ON_REWIRE, new OnRewire(infoMap -> {
            await(halfway, 2000);
            finished[0] = infoMap.methodInfo(m2).hasBeenInspected();
            asked.countDown();
            return infoMap;
        }));

        write("Size", "public class Size { public int one() { return 2; } }\n");
        Set<TypeInfo> changed = inspector.reloadSources(configuration, Map.of()).sourceHasChanged();
        inspector.parse(Map.of(), options.setInvalidated(t -> changed.contains(t) ? INVALID : REWIRE).build());
        assertEquals(0, asked.getCount(), "Y was copied");
        assertTrue(finished[0], "the copy of m2 that Y's analysis data gets is finished");
    }
}
