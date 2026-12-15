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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** The caller's value function, a fold over the tokens, and refusal function, per call and bound once. */
class CallerFunctionsTest {

    /** A token as its text, its range and the sequence it came in, so a test sees what was handed in place. */
    record Seen(String token, CharSequence in, int from, int to) {
    }

    private static final JsonPointerValue<List<Seen>> SEEN = (seen, token, from, to) -> {
        seen.add(new Seen(token.subSequence(from, to).toString(), token, from, to));
        return seen;
    };

    /** A refusal that answers every refusal with null, as a caller that must not be thrown at writes it. */
    private static final JsonPointerRefusal<List<Seen>> NOTHING = JsonPointerRefusal.of(
            (text, from, to, reason, index) -> null, (text, from, to, constraint, limit) -> null);

    @Test
    void eachTokenIsHandedInOrderToTheValueOfTheTokensBeforeIt() {
        JsonPointerValue<String> join = (value, token, from, to) -> value + "[" + token.subSequence(from, to) + "]";
        assertEquals(">[a][b/c][]", JsonPointer.parse("/a/b~1c/", ">", join, JsonPointerRefusal.throwing()));
        assertEquals(">", JsonPointer.parse("", ">", join, JsonPointerRefusal.throwing()));
    }

    @Test
    void aTokenWrittenAsItReadsIsHandedInTheCallersOwnText() {
        String text = "x=/ab/c~0d/";
        List<Seen> seen = JsonPointer.parse(text, 2, text.length(), new ArrayList<>(), SEEN,
                JsonPointerRefusal.throwing());
        assertEquals(List.of("ab", "c~d", ""), seen.stream().map(Seen::token).toList());
        assertSame(text, seen.get(0).in());
        assertEquals(3, seen.get(0).from());
        assertEquals(5, seen.get(0).to());
        assertEquals("c~d", seen.get(1).in());
        assertSame(text, seen.get(2).in());
    }

    @Test
    void aFragmentTokenNeedingNoDecodingIsHandedInPlace() {
        String text = "/ab/%41/c~0";
        List<Seen> seen = JsonPointer.parseFragment(text, new ArrayList<>(), SEEN, JsonPointerRefusal.throwing());
        assertEquals(List.of("ab", "A", "c~"), seen.stream().map(Seen::token).toList());
        assertSame(text, seen.get(0).in());
        assertEquals("A", seen.get(1).in());
    }

    @Test
    void overOctetsAnAsciiTokenIsHandedAsAViewOfTheArray() {
        byte[] text = "/ab/é/c~1".getBytes(StandardCharsets.UTF_8);
        List<Seen> seen = JsonPointer.parse(text, 0, text.length, new ArrayList<>(), SEEN,
                JsonPointerRefusal.throwing());
        assertEquals(List.of("ab", "é", "c/"), seen.stream().map(Seen::token).toList());
        assertEquals(text.length, seen.get(0).in().length());
        assertEquals(1, seen.get(0).from());
        assertEquals("é", seen.get(1).in());
    }

    @Test
    void aRefusedTextIsNeverHandedAToken() {
        List<Seen> seen = new ArrayList<>();
        Object answer = JsonPointer.parse("/a/b/~2", seen, SEEN, NOTHING);
        assertEquals(null, answer);
        assertTrue(seen.isEmpty());
    }

    @Test
    void theRefusalReceivesTheTextTheRangeTheReasonAndTheIndex() {
        String text = "xx/a/%zz";
        String answer = JsonPointer.parseFragment(text, 2, text.length(), "", (value, token, from, to) -> value,
                new Told());
        assertEquals(text + " 2 8 PERCENT 5", answer);
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        answer = JsonPointer.parseFragment(octets, 2, octets.length, "", (value, token, from, to) -> value,
                new Told());
        assertEquals(text + " 2 8 PERCENT 5", answer);
    }

    @Test
    void theRefusalReceivesOctetsAsTheCharactersOfTheirValues() {
        byte[] octets = {'/', (byte) 0xC3, 'a', (byte) 0xFF, (byte) 0x80};
        String characters = "/\u00C3a\u00FF\u0080";
        JsonPointerValue<String> same = (value, token, from, to) -> value;
        JsonPointerRefusal<String> read = JsonPointerRefusal.of((refused, from, to, reason, index) -> {
            StringBuilder each = new StringBuilder();
            for (int i = 0; i < refused.length(); i++) {
                each.append(refused.charAt(i));
            }
            assertEquals(characters, refused.toString());
            assertEquals("\u00C3a", refused.subSequence(1, 3).toString());
            return each.toString();
        }, (refused, from, to, constraint, limit) -> {
            throw new AssertionError(constraint);
        });
        assertEquals(characters, JsonPointer.parse(octets, 0, octets.length, "", same, read));
        assertEquals(characters, JsonPointer.parseFragment(octets, 0, octets.length, "", same, read));
    }

    @Test
    void throwingThrowsWhatParseThrows() {
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> JsonPointer.parse("/~", "", (value, token, from, to) -> value, JsonPointerRefusal.throwing()));
        assertEquals(Reason.ESCAPE, refused.reason());
        assertEquals(1, refused.index());
    }

    /** The refusal as the README writes it, of a caller that must not be thrown at. */
    private static final class Told implements JsonPointerRefusal<String> {

        @Override
        public String syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return text + " " + from + " " + to + " " + reason + " " + index;
        }

        @Override
        public String length(CharSequence text, int from, int to, Constraint constraint, int limit) {
            return text + " " + from + " " + to + " " + constraint + " " + limit;
        }
    }

    @Test
    void theRefusalReceivesTheLengthsConstraintAndTheLimitInForce() {
        JsonPointerValue<String> same = (value, token, from, to) -> value;
        JsonPointerParser parser = JsonPointer.parser().minLength(2).maxLength(4).build();
        String text = "xx/a/bc/d";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 2 7 MAX_LENGTH 4", parser.parse(text, 2, 7, "", same, new Told()));
        assertEquals(text + " 2 3 MIN_LENGTH 2", parser.parse(text, 2, 3, "", same, new Told()));
        assertEquals(text + " 2 7 MAX_LENGTH 4", parser.parse(octets, 2, 7, "", same, new Told()));
        assertEquals(text + " 2 3 MIN_LENGTH 2", parser.reader(same, new Told()).read(octets, 2, 3, ""));
        assertEquals(text + " 0 3 START 0", parser.parse(text, 0, 3, "", same, new Told()));
        String longer = "/".repeat(1025);
        assertEquals(longer + " 0 1025 MAX_LENGTH 1024", JsonPointer.reader(same, new Told()).read(longer, ""));
    }

    /** Each kind goes to its own function, with the arguments a refusal's method receives. */
    @Test
    void ofRoutesEachKindToItsOwnFunction() {
        JsonPointerRefusal<String> refusal = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> "syntax " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, limit) -> "length " + from + " " + to + " " + constraint + " " + limit);
        JsonPointerValue<String> same = (value, token, from, to) -> value;
        assertEquals("syntax 1 4 START 1", JsonPointer.parse("xa/bx", 1, 4, "", same, refusal));
        assertEquals("syntax 0 2 ESCAPE 1", JsonPointer.parse("/~".getBytes(StandardCharsets.US_ASCII), 0, 2, "", same,
                refusal));
        assertEquals("length 0 1025 MAX_LENGTH 1024", JsonPointer.parse("/".repeat(1025), "", same, refusal));
        assertEquals("length 0 2 MIN_LENGTH 3", JsonPointer.parser().minLength(3).build().parse("/a", "", same,
                refusal));
        assertEquals("read", JsonPointer.parse("/a", "read", same, refusal));
    }

    /** A refusal of lambdas answers a text past the limit, as its caller wrote it, and nothing is thrown. */
    @Test
    void aRefusalOfLambdasNeverThrowsForALongText() {
        List<Seen> seen = new ArrayList<>();
        String longer = "/".repeat(1 << 20);
        byte[] octets = longer.getBytes(StandardCharsets.US_ASCII);
        assertNull(JsonPointer.parse(longer, seen, SEEN, NOTHING));
        assertNull(JsonPointer.parse(octets, 0, octets.length, seen, SEEN, NOTHING));
        assertNull(JsonPointer.parseFragment(longer, seen, SEEN, NOTHING));
        assertNull(JsonPointer.reader(SEEN, NOTHING).read("~".repeat(5_000), seen));
        assertTrue(seen.isEmpty());
    }

    @Test
    void ofTakesNoNullFunction() {
        assertEquals("syntax", assertThrows(NullPointerException.class,
                () -> JsonPointerRefusal.of(null, (text, from, to, constraint, limit) -> null)).getMessage());
        assertEquals("length", assertThrows(NullPointerException.class,
                () -> JsonPointerRefusal.of((text, from, to, reason, index) -> null, null)).getMessage());
    }

    @Test
    void aPointerIsEvaluatedAsItIsRead() {
        Map<String, Object> document = Map.of("foo", List.of("bar", "baz"), "a/b", 1);
        JsonPointerValue<Object> step = (node, token, from, to) -> {
            if (node instanceof Map<?, ?> map) {
                return map.get(token.subSequence(from, to).toString());
            }
            if (node instanceof List<?> list) {
                long index = JsonPointer.arrayIndex(token, from, to);
                return index >= 0 && index < list.size() ? list.get((int) index) : null;
            }
            return null;
        };
        JsonPointerReader<Object> reader = JsonPointer.reader(step, JsonPointerRefusal.of(
                (text, from, to, reason, index) -> null, (text, from, to, constraint, limit) -> null));
        assertEquals("baz", reader.read("/foo/1", document));
        assertEquals(1, reader.read("/a~1b", document));
        assertEquals(null, reader.read("/foo/01", document));
        assertEquals(null, reader.read("/foo/~", document));
        assertSame(document, reader.read("", document));
        JsonPointerReader<Object> fragments = JsonPointer.fragmentReader(step, JsonPointerRefusal.of(
                (text, from, to, reason, index) -> null, (text, from, to, constraint, limit) -> null));
        assertEquals("bar", fragments.read("/foo/%30", document));
        byte[] octets = "#/foo/0".getBytes(StandardCharsets.US_ASCII);
        assertEquals("bar", fragments.read(octets, 1, octets.length, document));
        assertEquals("bar", reader.read(octets, 1, octets.length, document));
        assertEquals("bar", reader.read("x/foo/0", 1, 7, document));
    }

    @Test
    void theFunctionsMustNotBeNull() {
        JsonPointerValue<Object> value = (v, token, from, to) -> v;
        assertThrows(NullPointerException.class, () -> JsonPointer.parse("/a", null, null,
                JsonPointerRefusal.throwing()));
        assertThrows(NullPointerException.class, () -> JsonPointer.parse("/a", null, value, null));
        assertThrows(NullPointerException.class, () -> JsonPointer.reader(value, null));
    }
}
