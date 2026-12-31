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
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerFormat.Form;
import io.ltr8.jsonpointer.JsonPointerFormat.ReadRefusal;
import io.ltr8.jsonpointer.JsonPointerFormat.WriteRefusal;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The caller's value function, a fold over the tokens given at the read, and the refusals bound to a format by its
 * builder, which answer the exception a refused read throws.
 */
class CallerFunctionsTest {

    /** A token as its text, its range and the sequence it came in, so a test sees what was handed in place. */
    record Seen(String token, CharSequence in, int from, int to) {
    }

    /** A fold that starts each read given no start value from a list of its own. */
    private static final JsonPointerValue<List<Seen>> SEEN = JsonPointerValue.of(ArrayList::new,
            (seen, token, from, to) -> {
                seen.add(new Seen(token.subSequence(from, to).toString(), token, from, to));
                return seen;
            });

    private static final JsonPointerFormat TEXT = JsonPointerFormat.STANDARD;
    private static final JsonPointerFormat FRAGMENT = JsonPointerFormat.FRAGMENT;

    private static List<String> tokens(List<Seen> seen) {
        return seen.stream().map(Seen::token).toList();
    }

    @Test
    void eachTokenIsHandedInOrderToTheValueOfTheTokensBeforeIt() {
        JsonPointerValue<String> join = JsonPointerValue.of(() -> ">",
                (value, token, from, to) -> value + "[" + token.subSequence(from, to) + "]");
        assertEquals(">[a][b/c][]", TEXT.readValue("/a/b~1c/", join));
        assertEquals(">", TEXT.readValue("", join));
        assertEquals("<[a]", TEXT.readValue("/a", "<", join));
        assertEquals("<", TEXT.readValue("", "<", join));
    }

    /** One value function serves every input, and each hands it the same tokens. */
    @Test
    void theValueFunctionIsHandedTheSameTokensByEveryInput() {
        for (JsonPointerFormat format : List.of(TEXT, FRAGMENT)) {
            String text = "/a~1b/c";
            String buffer = "xy" + text + "z";
            byte[] octets = buffer.getBytes(StandardCharsets.US_ASCII);
            byte[] whole = text.getBytes(StandardCharsets.US_ASCII);
            for (List<Seen> seen : List.of(format.readValue(text, SEEN), format.readValue(buffer, 2, 9, SEEN),
                    format.readValue(new StringBuilder(buffer), 2, 9, SEEN), format.readValue(whole, 0, whole.length,
                    SEEN), format.readValue(octets, 2, 9, SEEN), format.readValue(text, new ArrayList<>(), SEEN),
                    format.readValue(buffer, 2, 9, new ArrayList<>(), SEEN),
                    format.readValue(octets, 2, 9, new ArrayList<>(), SEEN),
                    format.tryReadValue(octets, 2, 9, new ArrayList<>(), SEEN).orElseThrow())) {
                assertEquals(List.of("a/b", "c"), tokens(seen));
            }
        }
    }

    @Test
    void aFoldWhoseLastValueIsNullThrowsFromAReadAndATryRead() {
        JsonPointerValue<Object> nothing = JsonPointerValue.of(() -> "start", (value, token, from, to) -> null);
        assertThrows(NullPointerException.class, () -> TEXT.readValue("/a", nothing));
        assertThrows(NullPointerException.class, () -> TEXT.tryReadValue("/a", nothing),
                "empty is a refusal alone, and a null is none");
        assertEquals(Optional.of("start"), TEXT.tryReadValue("", nothing));
        assertThrows(NullPointerException.class, () -> TEXT.tryReadValue("", JsonPointerValue.of(() -> null,
                (value, token, from, to) -> value)));
    }

    /**
     * Every read through a value function, of each form, of text and of octets, from the function's start and from one
     * given: a fold whose last value is null is the same exception with the same message, and a refused text is still
     * an empty {@code tryReadValue}. A null between tokens is passed on.
     */
    @Test
    void aFoldWhoseLastValueIsNullIsTheSameNullPointerExceptionToEveryRead() {
        JsonPointerValue<Object> nothing = JsonPointerValue.of(() -> "start", (value, token, from, to) -> null);
        String text = "/a/b";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        for (JsonPointerFormat format : List.of(TEXT, FRAGMENT)) {
            for (Supplier<Object> read : List.<Supplier<Object>>of(() -> format.readValue(text, nothing),
                    () -> format.readValue(octets, 0, octets.length, nothing), () -> format.readValue(text, "s", nothing),
                    () -> format.readValue(octets, 0, octets.length, "s", nothing),
                    () -> format.tryReadValue(text, nothing), () -> format.tryReadValue(octets, 0, octets.length, nothing),
                    () -> format.tryReadValue(text, "s", nothing),
                    () -> format.tryReadValue(octets, 0, octets.length, "s", nothing))) {
                NullPointerException thrown = assertThrows(NullPointerException.class, read::get, format.form().name());
                assertEquals("the value function answered null", thrown.getMessage(), format.form().name());
            }
            assertEquals(Optional.empty(), format.tryReadValue("a", nothing), "a refusal is empty");
            assertEquals(Optional.empty(), format.tryReadValue("a", "s", nothing));
            assertEquals(Optional.of("b"), format.tryReadValue(text, JsonPointerValue.of(() -> "start",
                    (value, token, from, to) -> value == null ? token.subSequence(from, to).toString() : null)),
                    "a null between tokens is passed on");
        }
    }

    @Test
    void aTokenWrittenAsItReadsIsHandedInTheCallersOwnText() {
        String text = "x=/ab/c~0d/";
        List<Seen> seen = TEXT.readValue(text, 2, text.length(), SEEN);
        assertEquals(List.of("ab", "c~d", ""), tokens(seen));
        assertSame(text, seen.get(0).in());
        assertEquals(3, seen.get(0).from());
        assertEquals(5, seen.get(0).to());
        assertEquals("c~d", seen.get(1).in());
        assertSame(text, seen.get(2).in());
    }

    @Test
    void aFragmentTokenNeedingNoDecodingIsHandedInPlace() {
        String text = "/ab/%41/c~0";
        List<Seen> seen = FRAGMENT.readValue(text, SEEN);
        assertEquals(List.of("ab", "A", "c~"), tokens(seen));
        assertSame(text, seen.get(0).in());
        assertEquals("A", seen.get(1).in());
    }

    @Test
    void overOctetsAnAsciiTokenIsHandedAsAViewOfTheArray() {
        byte[] text = "/ab/é/c~1/d".getBytes(StandardCharsets.UTF_8);
        List<Seen> seen = TEXT.readValue(text, 0, text.length, SEEN);
        assertEquals(List.of("ab", "é", "c/", "d"), tokens(seen));
        assertEquals(text.length, seen.get(0).in().length());
        assertEquals(1, seen.get(0).from());
        assertEquals("é", seen.get(1).in());
        assertSame(seen.get(0).in(), seen.get(3).in(), "one view a read");
    }

    @Test
    void aRefusedTextIsNeverHandedAToken() {
        int[] calls = new int[2];
        JsonPointerValue<Object> counting = new JsonPointerValue<>() {

            @Override
            public Object start() {
                calls[0]++;
                return "start";
            }

            @Override
            public Object token(Object value, CharSequence token, int from, int to) {
                calls[1]++;
                return value;
            }
        };
        assertThrows(JsonPointerSyntaxException.class, () -> TEXT.readValue("/a/b/~2", counting));
        assertThrows(JsonPointerSyntaxException.class, () -> TEXT.readValue("/a/b/~2", "given", counting));
        assertThrows(JsonPointerConstraintException.class, () -> TEXT.readValue("/".repeat(1_025), counting));
        assertEquals(Optional.empty(), TEXT.tryReadValue("/a/b/~2", counting));
        assertEquals(0, calls[0] + calls[1], "neither start nor token is called for a refused text");
    }

    /** A read given no start value calls {@code start} once, so a fold that changes its value has one a read. */
    @Test
    void aReadGivenNoStartBeginsFromAFreshValueOfTheValueFunction() {
        List<Seen> first = TEXT.readValue("/a", SEEN);
        List<Seen> second = TEXT.readValue("/b", SEEN);
        List<Seen> third = TEXT.tryReadValue("/c", SEEN).orElseThrow();
        List<Seen> octets = TEXT.readValue("/d".getBytes(StandardCharsets.US_ASCII), 0, 2, SEEN);
        assertNotSame(first, second);
        assertNotSame(second, third);
        assertNotSame(third, octets);
        assertEquals(List.of("a"), tokens(first));
        assertEquals(List.of("b"), tokens(second));
        assertEquals(List.of("c"), tokens(third));
        assertEquals(List.of("d"), tokens(octets));
    }

    /** A read given a start value begins from it, and does not call {@code start}. */
    @Test
    void aReadGivenAStartBeginsFromIt() {
        JsonPointerValue<List<Seen>> noStart = JsonPointerValue.of(() -> {
            throw new AssertionError("start is called");
        }, SEEN::token);
        List<Seen> mine = new ArrayList<>();
        assertSame(mine, TEXT.readValue("/a/b", mine, noStart));
        assertSame(mine, TEXT.readValue("x/c", 1, 3, mine, noStart));
        assertSame(mine, TEXT.readValue("/d".getBytes(StandardCharsets.US_ASCII), 0, 2, mine, noStart));
        assertEquals(List.of("a", "b", "c", "d"), tokens(mine));
        assertSame(mine, TEXT.readValue("", mine, noStart));
        assertThrows(NullPointerException.class, () -> TEXT.readValue("", null, noStart));
        assertThrows(NullPointerException.class, () -> TEXT.tryReadValue("", null, noStart));
    }

    /** The default value function makes the pointer, after a start's tokens where it is given one. */
    @Test
    void thePointerValueReadsThePointerAfterItsStartsTokens() {
        JsonPointerValue<JsonPointer> pointer = JsonPointerValue.pointer();
        JsonPointer base = JsonPointer.of("a", "b");
        assertEquals(JsonPointer.of("a", "b", "c/d", ""), TEXT.readValue("/c~1d/", base, pointer));
        assertSame(base, TEXT.readValue("", base, pointer));
        assertThrows(NullPointerException.class, () -> TEXT.readValue("", null, pointer),
                "the empty text answers its start, and a read answers no null");
        assertEquals(JsonPointer.of("c"), TEXT.readValue("/c", null, pointer));
        assertEquals(JsonPointer.of("a", "b", "c"), TEXT.readValue("x/c", 1, 3, base, pointer));
        assertEquals(JsonPointer.of("a", "b", "é"),
                TEXT.readValue("/é".getBytes(StandardCharsets.UTF_8), 0, 3, base, pointer));
        assertEquals(JsonPointer.of("a", "b", "c d"), FRAGMENT.readValue("/c%20d", base, pointer));
        assertSame(JsonPointer.EMPTY, pointer.start());
        assertEquals(JsonPointer.of("a", "b", "c"), pointer.token(base, "x/c", 2, 3));
        assertEquals(JsonPointer.of("c"), pointer.token(null, "c", 0, 1));
    }

    @Test
    void ofTakesNoNullFunction() {
        assertEquals("start", assertThrows(NullPointerException.class,
                () -> JsonPointerValue.of(null, SEEN::token)).getMessage());
        assertEquals("token", assertThrows(NullPointerException.class,
                () -> JsonPointerValue.of(ArrayList::new, null)).getMessage());
    }

    /** A refusal is handed what the read was given: the sequence, the range, why and where, or the bound. */
    @Test
    void theRefusalReceivesTheTextTheRangeTheReasonAndTheIndex() {
        List<String> told = new ArrayList<>();
        ReadRefusal telling = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                told.add(text + " " + from + " " + to + " " + reason + " " + index);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                told.add(text + " " + from + " " + to + " " + constraint + " " + bound);
                return new IllegalStateException();
            }
        };
        JsonPointerFormat fragments = JsonPointerFormat.builder().form(Form.FRAGMENT).readRefusal(telling).build();
        String text = "xx/a/%zz";
        assertThrows(IllegalStateException.class, () -> fragments.readJsonPointer(text, 2, text.length()));
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertThrows(IllegalStateException.class, () -> fragments.readValue(octets, 2, octets.length, SEEN));
        JsonPointerFormat lengths = JsonPointerFormat.builder().minLength(2).maxLength(4).readRefusal(telling).build();
        String buffer = "xx/a/bc/d";
        assertThrows(IllegalStateException.class, () -> lengths.readJsonPointer(buffer, 2, 7));
        assertThrows(IllegalStateException.class, () -> lengths.readString(buffer.getBytes(StandardCharsets.US_ASCII),
                2, 3));
        assertEquals(List.of(text + " 2 8 PERCENT 5", text + " 2 8 PERCENT 5", buffer + " 2 7 MAX_LENGTH 4",
                buffer + " 2 3 MIN_LENGTH 2"), told);
    }

    @Test
    void theRefusalReceivesOctetsAsTheCharactersOfTheirValues() {
        byte[] octets = {'/', (byte) 0xC3, 'a', (byte) 0xFF, (byte) 0x80};
        String characters = "/Ãaÿ\u0080";
        List<String> seen = new ArrayList<>();
        ReadRefusal read = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence refused, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                StringBuilder each = new StringBuilder();
                for (int i = 0; i < refused.length(); i++) {
                    each.append(refused.charAt(i));
                }
                seen.add(each.toString());
                seen.add(refused.toString());
                seen.add(refused.subSequence(1, 3).toString());
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence refused, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                throw new AssertionError(constraint);
            }
        };
        for (Form form : Form.values()) {
            JsonPointerFormat format = JsonPointerFormat.builder().form(form).readRefusal(read).build();
            assertThrows(IllegalStateException.class, () -> format.readJsonPointer(octets, 0, octets.length));
        }
        assertEquals(List.of(characters, characters, "Ãa", characters, characters, "Ãa"), seen);
    }

    @Test
    void throwingThrowsTheLibrarysExceptions() {
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> JsonPointerFormat.builder().readRefusal(ReadRefusal.throwing()).build().readJsonPointer("/~"));
        assertEquals(Reason.ESCAPE, refused.reason());
        assertEquals(1, refused.index());
        JsonPointerConstraintException longer = assertThrows(JsonPointerConstraintException.class,
                () -> JsonPointerFormat.builder().maxLength(1).writeRefusal(WriteRefusal.throwing()).build()
                        .write(new StringBuilder(), JsonPointer.of("a")));
        assertEquals(List.of(Constraint.MAX_LENGTH, 1L), List.of(longer.constraint(), longer.bound()));
    }

    /** The document is the start value each read is given, so one format and one fold serve every document. */
    @Test
    void aPointerIsEvaluatedAsItIsRead() {
        Map<String, Object> document = Map.of("foo", List.of("bar", "baz"), "a/b", 1);
        // A node not found is the caller's own value, as TSON's missing node is: a read answers no null.
        Object missing = new Object();
        JsonPointerValue<Object> step = JsonPointerValue.of(() -> missing, (node, token, from, to) -> {
            if (node instanceof Map<?, ?> map) {
                Object found = map.get(token.subSequence(from, to).toString());
                return found != null ? found : missing;
            }
            if (node instanceof List<?> list) {
                long index = JsonPointer.arrayIndex(token, from, to);
                return index >= 0 && index < list.size() ? list.get((int) index) : missing;
            }
            return missing;
        });
        assertEquals("baz", TEXT.readValue("/foo/1", document, step));
        assertEquals(1, TEXT.readValue("/a~1b", document, step));
        assertSame(missing, TEXT.readValue("/foo/01", document, step));
        assertSame(missing, TEXT.readValue("/nothing/0", document, step));
        assertEquals(Optional.empty(), TEXT.tryReadValue("/foo/~", document, step));
        assertSame(document, TEXT.readValue("", document, step));
        assertEquals("bar", TEXT.readValue("/0", List.of("bar"), step));
        assertEquals("bar", FRAGMENT.readValue("/foo/%30", document, step));
        byte[] octets = "#/foo/0".getBytes(StandardCharsets.US_ASCII);
        assertEquals("bar", FRAGMENT.readValue(octets, 1, octets.length, document, step));
        assertEquals("bar", TEXT.readValue(octets, 1, octets.length, document, step));
        assertEquals("bar", TEXT.readValue("x/foo/0", 1, 7, document, step));
    }

    /** A refusal that answers a held exception never fails for a long text, and nothing is folded. */
    @Test
    void aHeldRefusalAnswersALongTextAndNothingIsFolded() {
        RuntimeException held = new IllegalStateException();
        ReadRefusal answering = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                return held;
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                return held;
            }
        };
        List<Seen> seen = new ArrayList<>();
        String longer = "/".repeat(1 << 20);
        byte[] octets = longer.getBytes(StandardCharsets.US_ASCII);
        JsonPointerFormat text = JsonPointerFormat.builder().readRefusal(answering).build();
        JsonPointerFormat fragment = JsonPointerFormat.builder().form(Form.FRAGMENT).readRefusal(answering).build();
        assertSame(held, assertThrows(IllegalStateException.class, () -> text.readValue(longer, seen, SEEN)));
        assertSame(held, assertThrows(IllegalStateException.class, () -> text.readValue(octets, 0, octets.length,
                SEEN)));
        assertSame(held, assertThrows(IllegalStateException.class, () -> fragment.readJsonPointer(longer)));
        assertSame(held, assertThrows(IllegalStateException.class, () -> text.readJsonPointer("~".repeat(5_000))));
        assertTrue(seen.isEmpty());
    }
}
