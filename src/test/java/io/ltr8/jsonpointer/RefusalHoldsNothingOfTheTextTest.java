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

    /** A refused text, read in the fragment form or not, by a parser with options or by none. */
    private record Refused(boolean fragment, JsonPointerParser.Builder<JsonPointer> options, String text,
            byte[] octets) {

        Refused(boolean fragment, JsonPointerParser.Builder<JsonPointer> options, String text) {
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
            new Refused(false, JsonPointer.parser().maxLength(3), "/QZXW"),
            new Refused(false, JsonPointer.parser().minLength(100), "/QZXW"),
            new Refused(true, null, "/QZ#XW"),
            new Refused(true, null, "/QZ XW"),
            new Refused(true, null, "/QZ%4XW"),
            new Refused(true, null, "/QZ%C3XW"),
            new Refused(true, null, "/QZ%7E2XW"),
            new Refused(true, null, "QZX/WV"),
            new Refused(true, null, "/QZéXW"),
            new Refused(true, null, "/QZX/" + "W".repeat(9_000)),
            new Refused(true, JsonPointer.fragmentParser().maxLength(3), "/QZXW"),
            new Refused(true, JsonPointer.fragmentParser().minLength(100), "/QZXW"));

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
        assertEquals(273, refusals);
    }

    /**
     * The fields an exception keeps are the reason and the index, or the constraint and its figure, none of the text,
     * and their base keeps none.
     */
    @Test
    void anExceptionKeepsNoFieldOfTheText() {
        assertEquals(Set.of("Reason reason", "int index"), fields(JsonPointerSyntaxException.class));
        assertEquals(Set.of("Constraint constraint", "int bound"), fields(JsonPointerConstraintException.class));
        assertEquals(Set.of(), fields(JsonPointerParserException.class));
    }

    @Test
    void aMessageStatesTheReasonAndTheIndexOrTheBoundAlone() {
        assertEquals("expected '/' at index 0", message(() -> JsonPointer.parse("QZX/WV")));
        assertEquals("expected '0' or '1' after '~' at index 5", message(() -> JsonPointer.parse("xy/QZ~2X", 2, 8)));
        byte[] ill = {'x', '/', 'Q', 'Z', (byte) 0xC3, 'X'};
        assertEquals("expected a Unicode character at index 4", message(() -> JsonPointer.parse(ill, 1, 6)));
        assertEquals("expected a character of a URI fragment at index 3", message(() -> JsonPointer.parseFragment(
                "/QZ#XW")));
        assertEquals("expected two hexadecimal digits after '%' at index 3",
                message(() -> JsonPointer.parseFragment("/QZ%4XW")));
        assertEquals("the text is longer than maxLength, 3 code points",
                message(() -> JsonPointer.parser().maxLength(3).build().parse("/QZXW")));
    }

    private static String message(Executable parse) {
        return assertThrows(RuntimeException.class, parse).getMessage();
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
     * in a longer buffer, and over its octets whole and ranged, by the parse to a pointer and by a parser reading with
     * the caller's value function, from its start and from one given.
     */
    private static List<RuntimeException> refusals(Refused refused) {
        boolean fragment = refused.fragment();
        JsonPointerParser.Builder<JsonPointer> options = refused.options() != null ? refused.options()
                : fragment ? JsonPointer.fragmentParser() : JsonPointer.parser();
        JsonPointerParser<JsonPointer> parser = options.build();
        JsonPointerParser<Object> folding = options.reading(SAME, JsonPointerRefusal.throwing()).build();
        List<Executable> parses = new ArrayList<>();
        String text = refused.text();
        if (text != null) {
            String buffer = "xy" + text + "z";
            int to = 2 + text.length();
            parses.addAll(List.of(
                    () -> parser.parse(text),
                    () -> parser.parse(new StringBuilder(text)),
                    () -> parser.parse(CharBuffer.wrap(text)),
                    () -> parser.parse(buffer, 2, to),
                    () -> folding.parse(text),
                    () -> folding.parse(new StringBuilder(buffer), 2, to),
                    () -> folding.parse(text, ""),
                    () -> folding.parse(buffer, 2, to, "")));
            if (refused.options() == null) {
                parses.addAll(fragment ? List.of(
                        () -> JsonPointer.parseFragment(text),
                        () -> JsonPointer.parseFragment(buffer, 2, to)) : List.of(
                        () -> JsonPointer.parse(text),
                        () -> JsonPointer.parse(buffer, 2, to)));
            }
        }
        byte[] octets = refused.octets();
        if (octets != null) {
            byte[] buffer = new byte[octets.length + 3];
            System.arraycopy(octets, 0, buffer, 2, octets.length);
            int to = 2 + octets.length;
            parses.addAll(List.of(
                    () -> parser.parse(octets, 0, octets.length),
                    () -> parser.parse(buffer, 2, to),
                    () -> folding.parse(buffer, 2, to),
                    () -> folding.parse(octets, 0, octets.length, ""),
                    () -> folding.parse(buffer, 2, to, "")));
            if (refused.options() == null) {
                parses.addAll(fragment ? List.of(
                        () -> JsonPointer.parseFragment(octets, 0, octets.length),
                        () -> JsonPointer.parseFragment(buffer, 2, to)) : List.of(
                        () -> JsonPointer.parse(octets, 0, octets.length),
                        () -> JsonPointer.parse(buffer, 2, to)));
            }
        }
        List<RuntimeException> thrown = new ArrayList<>();
        for (Executable parse : parses) {
            thrown.add(assertThrows(RuntimeException.class, parse, () -> refused + " was not refused"));
        }
        return thrown;
    }
}
