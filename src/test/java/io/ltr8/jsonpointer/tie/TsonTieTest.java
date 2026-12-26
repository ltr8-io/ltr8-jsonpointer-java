/*
 * Copyright (c) 2026, Litterat Pty Ltd. All Rights Reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package io.ltr8.jsonpointer.tie;

import static java.lang.invoke.MethodType.methodType;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.jsonpointer.JsonPointer;
import io.ltr8.jsonpointer.JsonPointerConstraintException;
import io.ltr8.jsonpointer.JsonPointerFormat;
import io.ltr8.jsonpointer.JsonPointerSyntaxException;
import io.ltr8.jsonpointer.JsonPointerValue;
import io.ltr8.jsonpointer.ReadRefusal;
import io.ltr8.jsonpointer.WriteRefusal;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.TypeVariable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * A caller shaped as TSON's tie: a type's facets, as TSON's records hold an atom's, made into one configured format,
 * and a field's Java type bound to method handles on it, {@code (CharSequence)T}, {@code (CharSequence,int,int)T}
 * and {@code (StringBuilder,T)void}, by signature alone, as TSON's tie binds them: no name and no table, so the format
 * must offer exactly one public method of each shape for each type it reads. A type of the caller's own is read through
 * the read whose last parameter takes its value function, inserted when the tie is made, and written through the write
 * of its parts, the record's components, in order. TSON has no type of a JSON Pointer; {@code PointerType} is this
 * test's, of the shape of TSON's text facets, and nothing of TSON is used.
 */
class TsonTieTest {

    /** The facets: the form, and the bounds on the text's length that TSON's text types name. */
    record PointerType(Optional<String> form, Optional<Long> minLength, Optional<Long> maxLength) {
    }

    /** A caller's diagnostic, which its refusals make so that the caller words its own message. */
    static final class Diagnostic extends RuntimeException {

        Diagnostic(String message) {
            super(message, null, false, false);
        }
    }

    static final ReadRefusal DIAGNOSE_READ = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                JsonPointerSyntaxException.Reason reason, int index) {
            return new Diagnostic("not a JSON Pointer: " + reason + " at " + (index - from));
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to,
                JsonPointerFormat format, JsonPointerConstraintException.Constraint constraint) {
            long bound = constraint == JsonPointerConstraintException.Constraint.MAX_LENGTH
                    ? format.maxLength() : format.minLength();
            return new Diagnostic("the pointer breaks " + constraint + " " + bound);
        }
    };

    static JsonPointerFormat configure(PointerType facets) {
        JsonPointerFormat.Builder builder = JsonPointerFormat.builder();
        facets.form().ifPresent(form -> builder.form(switch (form) {
            case "text" -> JsonPointerFormat.Form.TEXT;
            case "fragment" -> JsonPointerFormat.Form.FRAGMENT;
            default -> throw new IllegalArgumentException("no such form: " + form);
        }));
        facets.minLength().ifPresent(builder::minLength);
        facets.maxLength().ifPresent(builder::maxLength);
        return builder.build();
    }

    // The tie: a Java type to its read and its write, each a method handle bound to the format.

    record Tie(MethodHandle read, MethodHandle ranged, MethodHandle write) {
    }

    private static final MethodHandles.Lookup PUBLIC = MethodHandles.publicLookup();

    /**
     * The one public instance method of {@code of} that returns {@code result} and takes {@code parameters}, whatever
     * its name: none is no tie, and two would be a choice the tie cannot make.
     */
    static Method byShape(Class<?> of, Class<?> result, Class<?>... parameters) throws NoSuchMethodException {
        List<Method> found = new ArrayList<>();
        for (Method method : of.getMethods()) {
            if (!Modifier.isStatic(method.getModifiers()) && method.getReturnType() == result
                    && !(method.getGenericReturnType() instanceof TypeVariable<?>)
                    && Arrays.equals(method.getParameterTypes(), parameters)) {
                found.add(method);
            }
        }
        if (found.size() != 1) {
            throw new NoSuchMethodException(found.size() + " methods of " + of.getSimpleName() + " are "
                    + methodType(result, parameters));
        }
        return found.get(0);
    }

    /** The read, the ranged read and the write of {@code type} on {@code format}, found by their shapes alone. */
    static Tie tie(Object format, Class<?> type) throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        MethodHandle read = PUBLIC.unreflect(byShape(of, type, CharSequence.class)).bindTo(format);
        MethodHandle ranged = PUBLIC.unreflect(byShape(of, type, CharSequence.class, int.class, int.class))
                .bindTo(format);
        MethodHandle write = PUBLIC.unreflect(byShape(of, void.class, StringBuilder.class, type)).bindTo(format);
        return new Tie(read, ranged, write);
    }

    /**
     * The read and the write of a record of the caller's own: the read of a text and of the value function that
     * {@code value} is, inserted here, and the write of the record's components, in order, as the value function is
     * handed them. Each is found by its shape.
     */
    static Tie tieRecord(Object format, Class<? extends Record> type, Object value, MethodHandles.Lookup lookup)
            throws ReflectiveOperationException {
        Class<?> of = format.getClass();
        Method readValue = null;
        Method rangedValue = null;
        for (Method method : of.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            if (method.getGenericReturnType() instanceof TypeVariable<?> && parameters.length > 1
                    && parameters[0] == CharSequence.class && parameters[parameters.length - 1].isInstance(value)) {
                if (parameters.length == 2) {
                    readValue = method;
                } else if (parameters.length == 4 && parameters[1] == int.class && parameters[2] == int.class) {
                    rangedValue = method;
                }
            }
        }
        if (readValue == null || rangedValue == null) {
            throw new NoSuchMethodException("no read of " + of.getSimpleName() + " takes " + value);
        }
        MethodHandle read = MethodHandles.insertArguments(PUBLIC.unreflect(readValue).bindTo(format), 1, value)
                .asType(methodType(type, CharSequence.class));
        MethodHandle ranged = MethodHandles.insertArguments(PUBLIC.unreflect(rangedValue).bindTo(format), 3, value)
                .asType(methodType(type, CharSequence.class, int.class, int.class));
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parts = new Class<?>[components.length + 1];
        parts[0] = StringBuilder.class;
        MethodHandle[] accessors = new MethodHandle[components.length];
        int[] reorder = new int[components.length + 1];
        for (int i = 0; i < components.length; i++) {
            parts[i + 1] = components[i].getType();
            accessors[i] = lookup.unreflect(components[i].getAccessor());
            reorder[i + 1] = 1;
        }
        MethodHandle byParts = PUBLIC.unreflect(byShape(of, void.class, parts)).bindTo(format);
        MethodHandle write = MethodHandles.permuteArguments(MethodHandles.filterArguments(byParts, 1, accessors),
                methodType(void.class, StringBuilder.class, type), reorder);
        return new Tie(read, ranged, write);
    }

    // The tie in use.

    private static final PointerType ANY = new PointerType(Optional.empty(), Optional.empty(), Optional.empty());

    /**
     * The format offers exactly one read of each shape and one write for each host type it reads, and a type it reads
     * is exactly one it writes: the tie finds the same methods whatever they are named.
     */
    @Test
    void eachHostTypeHasOneReadOfEachShapeAndOneWrite() throws ReflectiveOperationException {
        Set<Class<?>> read = new HashSet<>();
        Set<Class<?>> written = new HashSet<>();
        for (Method method : JsonPointerFormat.class.getMethods()) {
            Class<?>[] parameters = method.getParameterTypes();
            boolean generic = method.getGenericReturnType() instanceof TypeVariable<?>;
            if (Modifier.isStatic(method.getModifiers()) || generic) {
                continue;
            }
            if (Arrays.equals(parameters, new Class<?>[] {CharSequence.class})) {
                read.add(method.getReturnType());
            } else if (method.getReturnType() == void.class && parameters.length == 2
                    && parameters[0] == StringBuilder.class) {
                written.add(parameters[1]);
            }
        }
        // boolean and Optional are isValid and the tryReads, which the tie does not bind; List is the write by parts.
        assertEquals(Set.of(JsonPointer.class, String.class, boolean.class, Optional.class), read);
        assertEquals(Set.of(JsonPointer.class, String.class, List.class), written);
        for (Class<?> type : List.of(JsonPointer.class, String.class)) {
            for (PointerType facets : List.of(ANY, new PointerType(Optional.of("fragment"), Optional.empty(),
                    Optional.of(64L)))) {
                Tie tie = tie(configure(facets), type);
                assertEquals(methodType(type, CharSequence.class), tie.read().type());
                assertEquals(methodType(type, CharSequence.class, int.class, int.class), tie.ranged().type());
                assertEquals(methodType(void.class, StringBuilder.class, type), tie.write().type());
            }
        }
        assertThrows(NoSuchMethodException.class, () -> tie(configure(ANY), List.class),
                "a type the format does not read is refused at configuration");
    }

    @Test
    void aPointerFieldReadsAndWritesAJsonPointerInItsForm() throws Throwable {
        Tie text = tie(configure(new PointerType(Optional.of("text"), Optional.empty(), Optional.of(16L))),
                JsonPointer.class);
        JsonPointer read = (JsonPointer) text.read().invokeExact((CharSequence) "/a~1b/0");
        assertEquals(JsonPointer.of("a/b", "0"), read);
        assertEquals(read, (JsonPointer) text.ranged().invokeExact((CharSequence) "x=/a~1b/0;", 2, 9));
        StringBuilder sink = new StringBuilder();
        text.write().invokeExact(sink, read);
        assertEquals("/a~1b/0", sink.toString());
        assertThrows(JsonPointerSyntaxException.class, () -> {
            JsonPointer unused = (JsonPointer) text.read().invokeExact((CharSequence) "a");
        });
        StringBuilder untouched = new StringBuilder("x");
        assertThrows(JsonPointerConstraintException.class, () -> {
            text.write().invokeExact(untouched, JsonPointer.of("0123456789abcdef"));
        });
        assertEquals("x", untouched.toString(), "a refused write appends nothing");

        Tie fragment = tie(configure(new PointerType(Optional.of("fragment"), Optional.empty(), Optional.empty())),
                JsonPointer.class);
        JsonPointer decoded = (JsonPointer) fragment.read().invokeExact((CharSequence) "/c%25d/%c3%a9");
        assertEquals(JsonPointer.of("c%d", "é"), decoded);
        sink.setLength(0);
        fragment.write().invokeExact(sink, decoded);
        assertEquals("/c%25d/%C3%A9", sink.toString(), "the fragment is written in its fewest encodings");
    }

    /** A {@code String} field keeps the text as given: every option judges it, and its write appends it. */
    @Test
    void aStringFieldIsJudgedByEveryOptionAndKeptAsGiven() throws Throwable {
        Tie text = tie(configure(new PointerType(Optional.of("fragment"), Optional.of(2L), Optional.empty())),
                String.class);
        String read = (String) text.read().invokeExact((CharSequence) "/c%25d/%c3%a9");
        assertEquals("/c%25d/%c3%a9", read);
        StringBuilder sink = new StringBuilder();
        text.write().invokeExact(sink, read);
        assertEquals("/c%25d/%c3%a9", sink.toString());
        assertThrows(JsonPointerConstraintException.class, () -> {
            text.write().invokeExact(sink, "/");
        });
        assertThrows(JsonPointerSyntaxException.class, () -> {
            text.write().invokeExact(sink, "/%zz");
        });
        assertEquals("/c%25d/%c3%a9", sink.toString());
    }

    /** A path of the caller's own: its tokens are the record's one component, read by a fold and written by parts. */
    record Path(List<String> tokens) {

        Path with(String token) {
            List<String> more = new ArrayList<>(tokens);
            more.add(token);
            return new Path(List.copyOf(more));
        }
    }

    static final JsonPointerValue<Path> PATH = JsonPointerValue.of(() -> new Path(List.of()),
            (path, token, from, to) -> path.with(token.subSequence(from, to).toString()));

    @Test
    void aTypeOfTheCallersOwnIsReadThroughItsValueFunctionAndWrittenByItsTokens() throws Throwable {
        Tie path = tieRecord(configure(ANY), Path.class, PATH, MethodHandles.lookup());
        assertEquals(methodType(Path.class, CharSequence.class), path.read().type());
        assertEquals(methodType(void.class, StringBuilder.class, Path.class), path.write().type());
        Path read = (Path) path.read().invokeExact((CharSequence) "/a~1b//~0");
        assertEquals(new Path(List.of("a/b", "", "~")), read);
        assertEquals(read, (Path) path.ranged().invokeExact((CharSequence) "[/a~1b//~0]", 1, 10));
        StringBuilder sink = new StringBuilder();
        path.write().invokeExact(sink, read);
        assertEquals("/a~1b//~0", sink.toString());
        assertThrows(IllegalArgumentException.class, () -> {
            path.write().invokeExact(new StringBuilder(), new Path(List.of("\uD800")));
        }, "a token no read hands a value function is the caller's error");
        assertThrows(NoSuchMethodException.class, () -> tieRecord(configure(ANY), Path.class, "no value function",
                MethodHandles.lookup()), "a value function the format does not take is refused at configuration");
    }

    /**
     * The caller's own refusals word the message, the write's from the value it was asked to write: a tie binds the
     * write once, as {@code (StringBuilder,T)void}, so the refusal on the builder is the only place the value is seen.
     */
    @Test
    void theCallersRefusalIsTheFormatsAndTheTieIsUnchanged() throws Throwable {
        JsonPointerFormat format = JsonPointerFormat.builder().maxLength(8).readRefusal(DIAGNOSE_READ)
                .writeRefusal(new WriteRefusal() {

                    @Override
                    public RuntimeException syntax(CharSequence text, JsonPointerFormat format,
                            JsonPointerSyntaxException.Reason reason, int index) {
                        return new Diagnostic("cannot write: " + reason + " at " + index);
                    }

                    @Override
                    public RuntimeException length(CharSequence text, JsonPointerFormat format,
                            JsonPointerConstraintException.Constraint constraint) {
                        return new Diagnostic("cannot write " + text.length() + " characters: " + constraint);
                    }

                    @Override
                    public RuntimeException length(JsonPointer pointer, JsonPointerFormat format,
                            JsonPointerConstraintException.Constraint constraint) {
                        long bound = constraint == JsonPointerConstraintException.Constraint.MAX_LENGTH
                                ? format.maxLength() : format.minLength();
                        return new Diagnostic("cannot write the pointer of " + pointer.tokens() + ": its text is "
                                + (constraint == JsonPointerConstraintException.Constraint.MAX_LENGTH
                                ? "longer than " : "shorter than ") + bound + " code points");
                    }

                    @Override
                    public RuntimeException length(List<? extends CharSequence> tokens,
                            JsonPointerFormat format, JsonPointerConstraintException.Constraint constraint) {
                        long bound = constraint == JsonPointerConstraintException.Constraint.MAX_LENGTH
                                ? format.maxLength() : format.minLength();
                        return new Diagnostic("cannot write the tokens " + tokens + ": " + constraint + " " + bound);
                    }
                }).build();
        Tie tie = tie(format, JsonPointer.class);
        assertEquals("not a JSON Pointer: ESCAPE at 3", assertThrows(Diagnostic.class, () -> {
            JsonPointer unused = (JsonPointer) tie.read().invokeExact((CharSequence) "/a/~2");
        }).getMessage());
        assertEquals("the pointer breaks MAX_LENGTH 8", assertThrows(Diagnostic.class, () -> {
            JsonPointer unused = (JsonPointer) tie.read().invokeExact((CharSequence) "/abcdefgh");
        }).getMessage());
        assertEquals("cannot write the pointer of [abcdefgh]: its text is longer than 8 code points",
                assertThrows(Diagnostic.class, () -> {
                    tie.write().invokeExact(new StringBuilder(), JsonPointer.of("abcdefgh"));
                }).getMessage());
        Tie text = tie(format, String.class);
        assertEquals("cannot write 9 characters: MAX_LENGTH", assertThrows(Diagnostic.class, () -> {
            text.write().invokeExact(new StringBuilder(), "/abcdefgh");
        }).getMessage());
        assertEquals("cannot write: ESCAPE at 3", assertThrows(Diagnostic.class, () -> {
            text.write().invokeExact(new StringBuilder(), "/a/~2");
        }).getMessage());
    }
}
