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

package io.codelaser.maddi.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Opposite of {@link NotNull}: indicates that the method, field or parameter potentially (but not necessarily)
 * holds the <code>null</code> value.
 */
@Retention(RetentionPolicy.CLASS)
@Target({ElementType.METHOD, ElementType.FIELD, ElementType.PARAMETER})
public @interface Nullable {

    /**
     * Parameter to mark that the annotation should be absent, or present.
     * In verification mode, <code>absent=true</code> means that an error will be raised
     * if the analyzer computes the annotation. In contract mode, it guarantees absence of the annotation.
     *
     * @return <code>true</code> when the annotation should be absent (verification mode) or must be absent (contract mode).
     */
    boolean absent() default false;

    /**
     * Parameter to set contract mode, even if the annotation occurs in a context
     * where verification mode is normal. Use <code>contract=true</code>
     * to override the computation of the analyzer.
     *
     * @return <code>true</code> when switching to contract mode.
     */
    boolean contract() default false;

    /**
     * this annotation is only written to stress to the user that the given field, method or parameter can be null.
     *
     * @return <code>true</code> when the annotation is implied; this is the default situation
     */
    boolean implied() default true;

    /**
     * The type arguments that may hold <code>null</code>, by position: <code>{1, 2}</code> on a
     * <code>BiFunction&lt;K, V, V&gt;</code> parameter says the function is called with a null second argument and may
     * return null (<code>Map.compute</code>'s remapping function). On an array type, <code>0</code> is its elements
     * (<code>Collection.toArray()</code>). One level deep; the other type arguments stay as their declaration says.
     * The analysis hints write it where the JDK's annotated API (JSpecify) annotates a type argument or array
     * component.
     *
     * @return the positions of the type arguments, or of the array's elements, that may be null
     */
    int[] nullableArguments() default {};

    /**
     * On a method: the return is null only when one of these arguments is null, by parameter position.
     * <code>@Nullable(onlyIfNull = 0)</code> on <code>String join(Collection&lt;?&gt; c, String sep)</code>, which starts
     * with <code>if (c == null) return null;</code>, says that a call passing a non-null collection has a non-null
     * result. Empty: the return may be null whatever the arguments.
     *
     * @return the positions of the parameters whose null alone the return passes on
     */
    int[] onlyIfNull() default {};

    /**
     * Any explanation for the presence of this annotion in this particular place.
     */
    String comment() default "";
}
