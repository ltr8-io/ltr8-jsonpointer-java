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
package io.ltr8.jsonpointer;

import static io.ltr8.jsonpointer.JsonPointerFormat.FRAGMENT;
import static io.ltr8.jsonpointer.JsonPointerFormat.STANDARD;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal holds nothing of the text, and is safe to log: a pointer names a place in a document, and may carry what
 * the document holds. Its message states the reason and the index, or the bound, and it has no cause, by every path:
 * text and octets, the pointer and the fragment, whole and ranged, syntax and length.
 */
class RefusalHoldsNothingOfTheTextTest {

    private static final JsonPointerValue<Object> SAME = JsonPointerValue.of(() -> "", (value, token, from, to) -> value);

    /** A refused text, read in the fragment form or not, by a format with options or by none. */
    private record Refused(boolean fragment, JsonPointerFormat.Builder options, String text, byte[] octets) {

        Refused(boolean fragment, JsonPointerFormat.Builder options, String text) {
            this(fragment, options, text, text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * The refused texts, of upper-case letters no message spells, so that any three characters of one in a message
     * are a piece of it.
     */
    private static final List<Refused> REFUSED = List.of(
            new Refused(false, null, "QZX/WV"),
            new Refused(false, null, "/QZ~2X"),
            new Refused(false, null, "/QZX~"),
            new Refused(false, null, "/QZ\uD800XW", null),
            new Refused(false, null, null, new byte[] {'/', 'Q', 'Z', (byte) 0xC3, 'X', 'W'}),
            new Refused(false, null, "/QZX/" + "W".repeat(2_000)),
            new Refused(false, JsonPointerFormat.builder().maxLength(3), "/QZXW"),
            new Refused(false, JsonPointerFormat.builder().minLength(100), "/QZXW"),
            new Refused(true, null, "/QZ#XW"),
            new Refused(true, null, "/QZ XW"),
            new Refused(true, null, "/QZ%4XW"),
            new Refused(true, null, "/QZ%C3XW"),
            new Refused(true, null, "/QZ%7E2XW"),
            new Refused(true, null, "QZX/WV"),
            new Refused(true, null, "/QZéXW"),
            new Refused(true, null, "/QZX/" + "W".repeat(9_000)),
            new Refused(true, JsonPointerFormat.builder().form(JsonPointerFormat.Form.FRAGMENT).maxLength(3), "/QZXW"),
            new Refused(true, JsonPointerFormat.builder().form(JsonPointerFormat.Form.FRAGMENT).minLength(100), "/QZXW"));

    @Test
    void noRefusalHoldsAPieceOfTheTextOrACause() throws Exception {
        Set<Reason> reasons = EnumSet.noneOf(Reason.class);
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        int refusals = 0;
        for (Refused refused : REFUSED) {
            for (RuntimeException thrown : refusals(refused)) {
                assertInstanceOf(JsonPointerParserException.class, thrown, thrown::getMessage);
                assertNull(thrown.getCause(), thrown::getMessage);
                assertEquals(0, thrown.getSuppressed().length, thrown::getMessage);
                for (String said : said(thrown)) {
                    if (refused.text() != null) {
                        assertHoldsNoPiece(refused.text(), said);
                    }
                    if (refused.octets() != null) {
                        assertHoldsNoPiece(new String(refused.octets(), StandardCharsets.UTF_8), said);
                        assertHoldsNoPiece(new String(refused.octets(), StandardCharsets.ISO_8859_1), said);
                    }
                }
                if (thrown instanceof JsonPointerSyntaxException syntax) {
                    reasons.add(syntax.reason());
                } else if (thrown instanceof JsonPointerConstraintException constraint) {
                    constraints.add(constraint.constraint());
                }
                refusals++;
            }
        }
        assertEquals(EnumSet.allOf(Reason.class), reasons);
        assertEquals(EnumSet.allOf(Constraint.class), constraints);
        assertEquals(289, refusals);
    }

    /**
     * The default write refusal keeps nothing of what a write was asked to write: a pointer, a caller's tokens and a
     * {@code String}, refused for a length above and below the bound, by a write into a {@code StringBuilder} and into
     * a {@code byte[]}, in both forms.
     */
    @Test
    void noWriteRefusalHoldsAPieceOfTheValue() throws Exception {
        List<String> tokens = List.of("QZXWV", "JKQZX");
        JsonPointer pointer = JsonPointer.of(tokens);
        int refusals = 0;
        Set<Constraint> constraints = EnumSet.noneOf(Constraint.class);
        for (JsonPointerFormat.Form form : JsonPointerFormat.Form.values()) {
            for (JsonPointerFormat format : List.of(JsonPointerFormat.builder().form(form).maxLength(5).build(),
                    JsonPointerFormat.builder().form(form).minLength(100).build())) {
                String text = form == JsonPointerFormat.Form.FRAGMENT ? pointer.fragment() : pointer.text();
                List<Executable> writes = List.of(
                        () -> format.write(new StringBuilder(), pointer),
                        () -> format.write(new byte[64], 0, pointer),
                        () -> format.write(new StringBuilder(), tokens),
                        () -> format.write(new StringBuilder(), text));
                for (Executable write : writes) {
                    RuntimeException thrown = assertThrows(RuntimeException.class, write);
                    assertInstanceOf(JsonPointerConstraintException.class, thrown, thrown::getMessage);
                    assertNull(thrown.getCause(), thrown::getMessage);
                    constraints.add(((JsonPointerConstraintException) thrown).constraint());
                    for (String said : said(thrown)) {
                        assertHoldsNoPiece(text, said);
                        for (String token : tokens) {
                            assertHoldsNoPiece(token, said);
                        }
                    }
                    refusals++;
                }
            }
        }
        assertEquals(EnumSet.allOf(Constraint.class), constraints);
        assertEquals(16, refusals);
        // A token the form cannot spell: its refusal holds the reason alone, and no piece of any token.
        List<String> lone = List.of("QZXWV", "JKQ\uD800ZX");
        for (JsonPointerFormat format : List.of(STANDARD, FRAGMENT)) {
            JsonPointerTextException thrown = assertThrows(JsonPointerTextException.class,
                    () -> format.write(new StringBuilder(), lone));
            assertNull(thrown.getCause(), thrown::getMessage);
            assertEquals("the value has no JSON Pointer text: a token holds a surrogate that is not half of a pair",
                    thrown.getMessage());
            for (String said : said(thrown)) {
                for (String token : lone) {
                    assertHoldsNoPiece(token, said);
                }
            }
        }
    }

    /**
     * The fields an exception keeps are the reason and the index, or the constraint and its figure, none of the text,
     * and their base keeps none.
     */
    @Test
    void anExceptionKeepsNoFieldOfTheText() {
        assertEquals(Set.of("Reason reason", "int index"), fields(JsonPointerSyntaxException.class));
        assertEquals(Set.of("Constraint constraint", "long bound", "long count"),
                fields(JsonPointerConstraintException.class));
        assertEquals(Set.of(), fields(JsonPointerParserException.class));
        assertEquals(Set.of("Reason reason"), fields(JsonPointerTextException.class));
    }

    @Test
    void aMessageStatesTheReasonAndTheIndexOrTheBoundAlone() {
        assertEquals("expected '/' at index 0", message(() -> STANDARD.readJsonPointer("QZX/WV")));
        assertEquals("expected '0' or '1' after '~' at index 5", message(() -> STANDARD.readJsonPointer("xy/QZ~2X", 2, 8)));
        byte[] ill = {'x', '/', 'Q', 'Z', (byte) 0xC3, 'X'};
        assertEquals("expected a Unicode character at index 4", message(() -> STANDARD.readJsonPointer(ill, 1, 6)));
        assertEquals("expected a character of a URI fragment at index 3", message(() -> FRAGMENT.readJsonPointer(
                "/QZ#XW")));
        assertEquals("expected two hexadecimal digits after '%' at index 3",
                message(() -> FRAGMENT.readJsonPointer("/QZ%4XW")));
        assertEquals("the text is longer than maxLength, 3 code points",
                message(() -> JsonPointerFormat.builder().maxLength(3).build().readJsonPointer("/QZXW")));
    }

    private static String message(Executable read) {
        return assertThrows(RuntimeException.class, read).getMessage();
    }

    private static void assertHoldsNoPiece(String text, String said) {
        for (int i = 0; i + 3 <= text.length(); i++) {
            String piece = text.substring(i, i + 3);
            assertFalse(said.contains(piece), () -> "\"" + said + "\" holds \"" + piece + "\" of the text");
        }
    }

    /** The message, the string and what every public accessor of the exception's own returns. */
    private static List<String> said(RuntimeException refused) throws Exception {
        List<String> said = new ArrayList<>(List.of(refused.getMessage(), refused.getLocalizedMessage(),
                refused.toString()));
        for (Method method : refused.getClass().getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !Modifier.isStatic(method.getModifiers())
                    && method.getParameterCount() == 0) {
                said.add(String.valueOf(method.invoke(refused)));
            }
        }
        return said;
    }

    private static Set<String> fields(Class<?> type) {
        Set<String> fields = new TreeSet<>();
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                fields.add(field.getType().getSimpleName() + " " + field.getName());
            }
        }
        return fields;
    }

    /**
     * The text refused by every path: over a {@code String}, a {@code StringBuilder} and a {@code CharBuffer}, ranged
     * in a longer buffer, and over its octets whole and ranged, by the read to a pointer, by a read with the caller's
     * value function, from its start and from one given, by {@code readString}, and by a write of the text as a
     * {@code String}.
     */
    private static List<RuntimeException> refusals(Refused refused) {
        boolean fragment = refused.fragment();
        JsonPointerFormat format = refused.options() != null ? refused.options().build()
                : fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD;
        List<Executable> reads = new ArrayList<>();
        String text = refused.text();
        if (text != null) {
            String buffer = "xy" + text + "z";
            int to = 2 + text.length();
            reads.addAll(List.of(
                    () -> format.readJsonPointer(text),
                    () -> format.readJsonPointer(new StringBuilder(text)),
                    () -> format.readJsonPointer(CharBuffer.wrap(text)),
                    () -> format.readJsonPointer(buffer, 2, to),
                    () -> format.readValue(text, SAME),
                    () -> format.readValue(new StringBuilder(buffer), 2, to, SAME),
                    () -> format.readValue(text, "", SAME),
                    () -> format.readValue(buffer, 2, to, "", SAME),
                    () -> format.readString(text),
                    () -> format.readString(buffer, 2, to),
                    () -> format.write(new StringBuilder(), text)));
        }
        byte[] octets = refused.octets();
        if (octets != null) {
            byte[] buffer = new byte[octets.length + 3];
            System.arraycopy(octets, 0, buffer, 2, octets.length);
            int to = 2 + octets.length;
            reads.addAll(List.of(
                    () -> format.readJsonPointer(octets, 0, octets.length),
                    () -> format.readJsonPointer(buffer, 2, to),
                    () -> format.readValue(buffer, 2, to, SAME),
                    () -> format.readValue(octets, 0, octets.length, "", SAME),
                    () -> format.readValue(buffer, 2, to, "", SAME),
                    () -> format.readString(buffer, 2, to)));
        }
        List<RuntimeException> thrown = new ArrayList<>();
        for (Executable read : reads) {
            thrown.add(assertThrows(RuntimeException.class, read, () -> refused + " was not refused"));
        }
        return thrown;
    }
}
