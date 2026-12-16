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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** The caller's value function, a fold over the tokens, and refusal function, bound to a parser by its builder. */
class CallerFunctionsTest {

    /** A token as its text, its range and the sequence it came in, so a test sees what was handed in place. */
    record Seen(String token, CharSequence in, int from, int to) {
    }

    /** A fold that starts each parse given no start value from a list of its own. */
    private static final JsonPointerValue<List<Seen>> SEEN = JsonPointerValue.of(ArrayList::new,
            (seen, token, from, to) -> {
                seen.add(new Seen(token.subSequence(from, to).toString(), token, from, to));
                return seen;
            });

    /** A refusal that answers every refusal with null, as a caller that must not be thrown at writes it. */
    private static final JsonPointerRefusal<List<Seen>> NOTHING = JsonPointerRefusal.of(
            (text, from, to, reason, index) -> null, (text, from, to, constraint, limit) -> null);

    private static final JsonPointerParser<List<Seen>> TEXT = JsonPointer.parser().reading(SEEN, NOTHING).build();
    private static final JsonPointerParser<List<Seen>> FRAGMENT = JsonPointer.fragmentParser().reading(SEEN, NOTHING)
            .build();

    private static JsonPointerValue<String> same(String start) {
        return JsonPointerValue.of(() -> start, (value, token, from, to) -> value);
    }

    private static List<String> tokens(List<Seen> seen) {
        return seen.stream().map(Seen::token).toList();
    }

    @Test
    void eachTokenIsHandedInOrderToTheValueOfTheTokensBeforeIt() {
        JsonPointerValue<String> join = JsonPointerValue.of(() -> ">",
                (value, token, from, to) -> value + "[" + token.subSequence(from, to) + "]");
        JsonPointerParser<String> joined = JsonPointer.parser().reading(join, JsonPointerRefusal.throwing()).build();
        assertEquals(">[a][b/c][]", joined.parse("/a/b~1c/"));
        assertEquals(">", joined.parse(""));
        assertEquals("<[a]", joined.parse("/a", "<"));
        assertEquals("<", joined.parse("", "<"));
    }

    @Test
    void aTokenWrittenAsItReadsIsHandedInTheCallersOwnText() {
        String text = "x=/ab/c~0d/";
        List<Seen> seen = TEXT.parse(text, 2, text.length());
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
        List<Seen> seen = FRAGMENT.parse(text);
        assertEquals(List.of("ab", "A", "c~"), tokens(seen));
        assertSame(text, seen.get(0).in());
        assertEquals("A", seen.get(1).in());
    }

    @Test
    void overOctetsAnAsciiTokenIsHandedAsAViewOfTheArray() {
        byte[] text = "/ab/é/c~1/d".getBytes(StandardCharsets.UTF_8);
        List<Seen> seen = TEXT.parse(text, 0, text.length);
        assertEquals(List.of("ab", "é", "c/", "d"), tokens(seen));
        assertEquals(text.length, seen.get(0).in().length());
        assertEquals(1, seen.get(0).from());
        assertEquals("é", seen.get(1).in());
        assertSame(seen.get(0).in(), seen.get(3).in(), "one view a parse");
    }

    /** Whole and ranged, over text and octets, in both forms: each token in order, each refusal its arguments. */
    @Test
    void theBoundFunctionsReceiveWhatEachInputHandsThem() {
        record Told(String kind, int from, int to, Object why, int at) {
        }
        List<Told> told = new ArrayList<>();
        JsonPointerRefusal<List<Seen>> telling = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> {
                    told.add(new Told(text.toString(), from, to, reason, index));
                    return null;
                },
                (text, from, to, constraint, limit) -> {
                    told.add(new Told(text.toString(), from, to, constraint, limit));
                    return null;
                });
        for (boolean fragment : new boolean[] {false, true}) {
            JsonPointerParser<List<Seen>> parser = (fragment ? JsonPointer.fragmentParser() : JsonPointer.parser())
                    .maxLength(9).reading(SEEN, telling).build();
            String text = "/a~1b/c";
            String buffer = "xy" + text + "z";
            byte[] octets = buffer.getBytes(StandardCharsets.US_ASCII);
            byte[] whole = text.getBytes(StandardCharsets.US_ASCII);
            for (List<Seen> seen : List.of(parser.parse(text), parser.parse(buffer, 2, 9),
                    parser.parse(new StringBuilder(buffer), 2, 9), parser.parse(whole, 0, whole.length),
                    parser.parse(octets, 2, 9), parser.parse(text, new ArrayList<>()),
                    parser.parse(buffer, 2, 9, new ArrayList<>()), parser.parse(octets, 2, 9, new ArrayList<>()))) {
                assertEquals(List.of("a/b", "c"), tokens(seen));
            }
            assertTrue(told.isEmpty());

            String refused = "xy/a/~2z";
            byte[] refusedOctets = refused.getBytes(StandardCharsets.US_ASCII);
            assertNull(parser.parse(refused, 2, 7));
            assertNull(parser.parse(refusedOctets, 2, 7));
            assertNull(parser.parse(refused, 2, 7, new ArrayList<>()));
            assertNull(parser.parse(refusedOctets, 2, 7, new ArrayList<>()));
            assertNull(parser.parse("/a/~2"));
            Told syntax = new Told(refused, 2, 7, Reason.ESCAPE, 5);
            assertEquals(List.of(syntax, syntax, syntax, syntax, new Told("/a/~2", 0, 5, Reason.ESCAPE, 3)), told);
            told.clear();

            String longer = "xy/abcdefghiz";
            assertNull(parser.parse(longer, 2, 12));
            assertNull(parser.parse(longer.getBytes(StandardCharsets.US_ASCII), 2, 12, new ArrayList<>()));
            Told length = new Told(longer, 2, 12, Constraint.MAX_LENGTH, 9);
            assertEquals(List.of(length, length), told);
            told.clear();
        }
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
        JsonPointerParser<Object> parser = JsonPointer.parser().reading(counting, JsonPointerRefusal.of(
                (text, from, to, reason, index) -> "refused", (text, from, to, constraint, limit) -> "long")).build();
        assertEquals("refused", parser.parse("/a/b/~2"));
        assertEquals("refused", parser.parse("/a/b/~2", "given"));
        assertEquals("long", parser.parse("/".repeat(1_025)));
        assertEquals(Optional.empty(), parser.tryParse("/a/b/~2"));
        assertEquals(0, calls[0] + calls[1], "neither start nor token is called for a refused text");
    }

    /** A parse given no start value calls {@code start} once, so a fold that changes its value has one a parse. */
    @Test
    void aParseGivenNoStartBeginsFromAFreshValueOfTheValueFunction() {
        List<Seen> first = TEXT.parse("/a");
        List<Seen> second = TEXT.parse("/b");
        List<Seen> third = TEXT.tryParse("/c").orElseThrow();
        List<Seen> octets = TEXT.parse("/d".getBytes(StandardCharsets.US_ASCII), 0, 2);
        assertNotSame(first, second);
        assertNotSame(second, third);
        assertNotSame(third, octets);
        assertEquals(List.of("a"), tokens(first));
        assertEquals(List.of("b"), tokens(second));
        assertEquals(List.of("c"), tokens(third));
        assertEquals(List.of("d"), tokens(octets));
    }

    /** A parse given a start value begins from it, and does not call {@code start}. */
    @Test
    void aParseGivenAStartBeginsFromIt() {
        JsonPointerValue<List<Seen>> noStart = JsonPointerValue.of(() -> {
            throw new AssertionError("start is called");
        }, SEEN::token);
        JsonPointerParser<List<Seen>> parser = JsonPointer.parser().reading(noStart, NOTHING).build();
        List<Seen> mine = new ArrayList<>();
        assertSame(mine, parser.parse("/a/b", mine));
        assertSame(mine, parser.parse("x/c", 1, 3, mine));
        assertSame(mine, parser.parse("/d".getBytes(StandardCharsets.US_ASCII), 0, 2, mine));
        assertEquals(List.of("a", "b", "c", "d"), tokens(mine));
        assertSame(mine, parser.parse("", mine));
        assertNull(parser.parse("", null));
    }

    @Test
    void tryParseFoldsWithTheBoundValueAndNeverCallsTheBoundRefusal() {
        JsonPointerRefusal<List<Seen>> never = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> {
                    throw new AssertionError("syntax is called");
                },
                (text, from, to, constraint, limit) -> {
                    throw new AssertionError("length is called");
                });
        JsonPointerParser<List<Seen>> parser = JsonPointer.parser().maxLength(8).reading(SEEN, never).build();
        byte[] octets = "x/a/~2/b".getBytes(StandardCharsets.US_ASCII);
        assertEquals(List.of("a", "b"), tokens(parser.tryParse("/a/b").orElseThrow()));
        assertEquals(List.of("a"), tokens(parser.tryParse("x/a/~2", 1, 3).orElseThrow()));
        assertEquals(List.of("a"), tokens(parser.tryParse(octets, 1, 3).orElseThrow()));
        assertEquals(Optional.empty(), parser.tryParse("/a/~2"));
        assertEquals(Optional.empty(), parser.tryParse("x/a/~2", 1, 6));
        assertEquals(Optional.empty(), parser.tryParse(octets, 1, 6));
        assertEquals(Optional.empty(), parser.tryParse("/abcdefgh"));
        JsonPointerParser<List<Seen>> fragments = JsonPointer.fragmentParser().reading(SEEN, never).build();
        assertEquals(List.of("a b"), tokens(fragments.tryParse("/a%20b").orElseThrow()));
        assertEquals(Optional.empty(), fragments.tryParse("/a%2"));
    }

    @Test
    void isValidCallsNeitherFunction() {
        JsonPointerValue<Object> value = JsonPointerValue.of(() -> {
            throw new AssertionError("start is called");
        }, (v, token, from, to) -> {
            throw new AssertionError("token is called");
        });
        JsonPointerRefusal<Object> refusal = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> {
                    throw new AssertionError("syntax is called");
                },
                (text, from, to, constraint, limit) -> {
                    throw new AssertionError("length is called");
                });
        JsonPointerParser<Object> parser = JsonPointer.parser().reading(value, refusal).build();
        byte[] octets = "/a/~2".getBytes(StandardCharsets.US_ASCII);
        assertTrue(parser.isValid("/a"));
        assertTrue(!parser.isValid("/a/~2"));
        assertTrue(parser.isValid(octets, 0, 2));
        assertTrue(!parser.isValid(octets, 0, 5));
        assertTrue(!parser.isValid("/".repeat(1_025)));
        assertTrue(parser.isValid("x/a", 1, 3));
    }

    /** A fold that returns null makes {@code parse} return null and {@code tryParse} empty, as {@code Optional} does. */
    @Test
    void aFoldReturningNullIsNullToParseAndEmptyToTryParse() {
        JsonPointerParser<Object> parser = JsonPointer.parser().reading(
                JsonPointerValue.<Object>of(() -> "start", (value, token, from, to) -> null), JsonPointerRefusal.throwing())
                .build();
        assertNull(parser.parse("/a"));
        assertEquals(Optional.empty(), parser.tryParse("/a"));
        assertEquals(Optional.of("start"), parser.tryParse(""));
        JsonPointerParser<Object> fromNull = JsonPointer.parser().reading(
                JsonPointerValue.of(() -> null, (value, token, from, to) -> value), JsonPointerRefusal.throwing())
                .build();
        assertEquals(Optional.empty(), fromNull.tryParse(""));
    }

    /** The README's validating parser: it agrees with {@code isValid}, and its refusal is told why and where. */
    @Test
    void aBooleanParserValidatesAndItsRefusalKeepsTheReasonAndIndex() {
        final class Why {
            Enum<?> code;
            int index = -1;
        }
        Why why = new Why();
        JsonPointerParser<Boolean> valid = JsonPointer.parser()
                .reading(JsonPointerValue.of(() -> Boolean.TRUE, (ok, token, from, to) -> ok), JsonPointerRefusal.of(
                        (text, from, to, reason, index) -> {
                            why.code = reason;
                            why.index = index;
                            return Boolean.FALSE;
                        },
                        (text, from, to, constraint, limit) -> {
                            why.code = constraint;
                            return Boolean.FALSE;
                        }))
                .build();
        assertSame(Boolean.TRUE, valid.parse("/a~1b/0"));
        assertSame(Boolean.TRUE, valid.parse(""));
        assertSame(Boolean.TRUE, valid.parse("</a>", 1, 3));
        assertSame(Boolean.TRUE, valid.parse("/é".getBytes(StandardCharsets.UTF_8), 0, 3));
        assertNull(why.code, "no refusal was called");

        assertSame(Boolean.FALSE, valid.parse("</a/~2>", 1, 6));
        assertEquals(Reason.ESCAPE + " 4", why.code + " " + why.index);
        assertSame(Boolean.FALSE, valid.parse("a"));
        assertEquals(Reason.START + " 0", why.code + " " + why.index);
        assertSame(Boolean.FALSE, valid.parse("/".repeat(1_025)));
        assertSame(Constraint.MAX_LENGTH, why.code);

        for (String text : List.of("", "/a", "a", "/~", "/~01", "/\uD800", "/".repeat(1_025))) {
            assertEquals(JsonPointer.isValid(text), valid.parse(text), text);
        }
    }

    @Test
    void readingLeavesTheBuilderItIsCalledOnAsItWas() {
        JsonPointerParser.Builder<JsonPointer> options = JsonPointer.parser().maxLength(4);
        JsonPointerParser<String> reading = options.reading(same("read"), JsonPointerRefusal.throwing()).build();
        options.maxLength(8);
        JsonPointerParser<JsonPointer> pointers = options.build();
        assertEquals(JsonPointer.of("abcdef"), pointers.parse("/abcdef"));
        assertEquals("read", reading.parse("/abc"));
        assertThrows(JsonPointerConstraintException.class, () -> reading.parse("/abcdef"));
    }

    @Test
    void readingKeepsTheFormAndTheOptionsGivenBeforeIt() {
        JsonPointerParser<String> fragments = JsonPointer.fragmentParser().minLength(2).maxLength(4)
                .reading(same(""), JsonPointerRefusal.of((text, from, to, reason, index) -> reason.name(),
                        (text, from, to, constraint, limit) -> constraint + " " + limit))
                .build();
        assertEquals("", fragments.parse("/%41"));
        assertEquals("PERCENT", fragments.parse("/%4"));
        assertEquals("MIN_LENGTH 2", fragments.parse("/"));
        assertEquals("MAX_LENGTH 4", fragments.parse("/%41b"));
        assertEquals("maxLength, 65537, is greater than 65536, the most it may be", assertThrows(
                IllegalArgumentException.class, () -> JsonPointer.fragmentParser().reading(same(""),
                        JsonPointerRefusal.throwing()).maxLength(65_537).build()).getMessage());
    }

    @Test
    void readingTakesNoNullFunction() {
        assertEquals("value", assertThrows(NullPointerException.class,
                () -> JsonPointer.parser().reading(null, JsonPointerRefusal.throwing())).getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> JsonPointer.parser().reading(SEEN, null)).getMessage());
        assertEquals("start", assertThrows(NullPointerException.class,
                () -> JsonPointerValue.of(null, SEEN::token)).getMessage());
        assertEquals("token", assertThrows(NullPointerException.class,
                () -> JsonPointerValue.of(ArrayList::new, null)).getMessage());
    }

    /** The defaults are the pointer and {@code throwing()}, and a parser bound to them reads as {@code JsonPointer}. */
    @Test
    void thePointerValueReadsThePointerAfterItsStartsTokens() {
        JsonPointerParser<JsonPointer> parser = JsonPointer.parser().build();
        JsonPointer base = JsonPointer.of("a", "b");
        assertEquals(JsonPointer.of("a", "b", "c/d", ""), parser.parse("/c~1d/", base));
        assertEquals("/a/b/c~1d/", parser.parse("/c~1d/", base).text());
        assertSame(base, parser.parse("", base));
        assertNull(parser.parse("", null));
        assertEquals(JsonPointer.of("c"), parser.parse("/c", null));
        assertEquals(JsonPointer.of("a", "b", "c"), parser.parse("x/c", 1, 3, base));
        assertEquals(JsonPointer.of("a", "b", "é"),
                parser.parse("/é".getBytes(StandardCharsets.UTF_8), 0, 3, base));
        assertEquals(JsonPointer.of("a", "b", "c d"), JsonPointer.fragmentParser().build().parse("/c%20d", base));

        JsonPointerValue<JsonPointer> pointer = JsonPointerValue.pointer();
        assertSame(JsonPointer.EMPTY, pointer.start());
        assertEquals(JsonPointer.of("a", "b", "c"), pointer.token(base, "x/c", 2, 3));
        assertEquals(JsonPointer.of("c"), pointer.token(null, "c", 0, 1));
        JsonPointerParser<JsonPointer> lenient = JsonPointer.parser().reading(pointer, JsonPointerRefusal.of(
                (text, from, to, reason, index) -> JsonPointer.EMPTY,
                (text, from, to, constraint, limit) -> JsonPointer.EMPTY)).build();
        assertEquals(JsonPointer.of("a"), lenient.parse("/a"));
        assertSame(JsonPointer.EMPTY, lenient.parse("/~"));
    }

    /** The parser that builds the pointer directly answers what a fold through the pointer value's methods does. */
    @Test
    void thePointerValueAgreesWithAFoldThroughItsOwnMethodsFromEveryStart() {
        JsonPointerValue<JsonPointer> p = JsonPointerValue.pointer();
        JsonPointerValue<JsonPointer> folded = JsonPointerValue.of(p::start, p::token);
        JsonPointerParser<JsonPointer> text = JsonPointer.parser().build();
        JsonPointerParser<JsonPointer> textFold = JsonPointer.parser().reading(folded, JsonPointerRefusal.throwing())
                .build();
        JsonPointerParser<JsonPointer> fragment = JsonPointer.fragmentParser().build();
        JsonPointerParser<JsonPointer> fragmentFold = JsonPointer.fragmentParser()
                .reading(folded, JsonPointerRefusal.throwing()).build();
        List<JsonPointer> starts = new ArrayList<>(List.of(JsonPointer.EMPTY, JsonPointer.of("x", "y")));
        starts.add(null);
        for (String each : List.of("", "/a", "/a~1b/~0", "/é/😀")) {
            agree(text, textFold, each, starts);
        }
        for (String each : List.of("", "/a", "/c%20d/~0", "/%C3%A9/$")) {
            agree(fragment, fragmentFold, each, starts);
        }
    }

    private static void agree(JsonPointerParser<JsonPointer> direct, JsonPointerParser<JsonPointer> folded, String text,
            List<JsonPointer> starts) {
        byte[] octets = text.getBytes(StandardCharsets.UTF_8);
        String ranged = "x" + text + "y";
        assertEquals(folded.parse(text), direct.parse(text), text);
        assertEquals(folded.parse(octets, 0, octets.length), direct.parse(octets, 0, octets.length), text);
        for (JsonPointer start : starts) {
            String at = text + " from " + start;
            assertEquals(folded.parse(text, start), direct.parse(text, start), at);
            assertEquals(folded.parse(ranged, 1, ranged.length() - 1, start),
                    direct.parse(ranged, 1, ranged.length() - 1, start), at);
            assertEquals(folded.parse(octets, 0, octets.length, start), direct.parse(octets, 0, octets.length, start),
                    at);
        }
    }

    @Test
    void theRefusalReceivesTheTextTheRangeTheReasonAndTheIndex() {
        String text = "xx/a/%zz";
        JsonPointerParser<String> parser = JsonPointer.fragmentParser().reading(same(""), new Told()).build();
        assertEquals(text + " 2 8 PERCENT 5", parser.parse(text, 2, text.length()));
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 2 8 PERCENT 5", parser.parse(octets, 2, octets.length));
    }

    @Test
    void theRefusalReceivesOctetsAsTheCharactersOfTheirValues() {
        byte[] octets = {'/', (byte) 0xC3, 'a', (byte) 0xFF, (byte) 0x80};
        String characters = "/Ãaÿ\u0080";
        JsonPointerRefusal<String> read = JsonPointerRefusal.of((refused, from, to, reason, index) -> {
            StringBuilder each = new StringBuilder();
            for (int i = 0; i < refused.length(); i++) {
                each.append(refused.charAt(i));
            }
            assertEquals(characters, refused.toString());
            assertEquals("Ãa", refused.subSequence(1, 3).toString());
            return each.toString();
        }, (refused, from, to, constraint, limit) -> {
            throw new AssertionError(constraint);
        });
        assertEquals(characters, JsonPointer.parser().reading(same(""), read).build().parse(octets, 0, octets.length));
        assertEquals(characters, JsonPointer.fragmentParser().reading(same(""), read).build()
                .parse(octets, 0, octets.length, ""));
    }

    @Test
    void throwingThrowsWhatParseThrows() {
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> JsonPointer.parser().reading(same(""), JsonPointerRefusal.throwing()).build().parse("/~"));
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
        JsonPointerParser<String> parser = JsonPointer.parser().minLength(2).maxLength(4).reading(same(""), new Told())
                .build();
        String text = "xx/a/bc/d";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        assertEquals(text + " 2 7 MAX_LENGTH 4", parser.parse(text, 2, 7));
        assertEquals(text + " 2 3 MIN_LENGTH 2", parser.parse(text, 2, 3, ""));
        assertEquals(text + " 2 7 MAX_LENGTH 4", parser.parse(octets, 2, 7));
        assertEquals(text + " 2 3 MIN_LENGTH 2", parser.parse(octets, 2, 3, ""));
        assertEquals(text + " 0 3 START 0", parser.parse(text, 0, 3));
        String longer = "/".repeat(1025);
        assertEquals(longer + " 0 1025 MAX_LENGTH 1024",
                JsonPointer.parser().reading(same(""), new Told()).build().parse(longer));
    }

    /** Each kind goes to its own function, with the arguments a refusal's method receives. */
    @Test
    void ofRoutesEachKindToItsOwnFunction() {
        JsonPointerRefusal<String> refusal = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> "syntax " + from + " " + to + " " + reason + " " + index,
                (text, from, to, constraint, limit) -> "length " + from + " " + to + " " + constraint + " " + limit);
        JsonPointerParser<String> parser = JsonPointer.parser().reading(same("read"), refusal).build();
        assertEquals("syntax 1 4 START 1", parser.parse("xa/bx", 1, 4));
        assertEquals("syntax 0 2 ESCAPE 1", parser.parse("/~".getBytes(StandardCharsets.US_ASCII), 0, 2));
        assertEquals("length 0 1025 MAX_LENGTH 1024", parser.parse("/".repeat(1025)));
        assertEquals("length 0 2 MIN_LENGTH 3", JsonPointer.parser().minLength(3).reading(same(""), refusal).build()
                .parse("/a"));
        assertEquals("read", parser.parse("/a"));
    }

    /** A refusal of lambdas answers a text past the limit, as its caller wrote it, and nothing is thrown. */
    @Test
    void aRefusalOfLambdasNeverThrowsForALongText() {
        List<Seen> seen = new ArrayList<>();
        String longer = "/".repeat(1 << 20);
        byte[] octets = longer.getBytes(StandardCharsets.US_ASCII);
        assertNull(TEXT.parse(longer, seen));
        assertNull(TEXT.parse(octets, 0, octets.length));
        assertNull(FRAGMENT.parse(longer));
        assertNull(TEXT.parse("~".repeat(5_000)));
        assertTrue(seen.isEmpty());
    }

    @Test
    void ofTakesNoNullFunction() {
        assertEquals("syntax", assertThrows(NullPointerException.class,
                () -> JsonPointerRefusal.of(null, (text, from, to, constraint, limit) -> null)).getMessage());
        assertEquals("length", assertThrows(NullPointerException.class,
                () -> JsonPointerRefusal.of((text, from, to, reason, index) -> null, null)).getMessage());
    }

    /** The document is the start value each parse is given, so one parser serves every document. */
    @Test
    void aPointerIsEvaluatedAsItIsRead() {
        Map<String, Object> document = Map.of("foo", List.of("bar", "baz"), "a/b", 1);
        JsonPointerValue<Object> step = JsonPointerValue.of(() -> null, (node, token, from, to) -> {
            if (node instanceof Map<?, ?> map) {
                return map.get(token.subSequence(from, to).toString());
            }
            if (node instanceof List<?> list) {
                long index = JsonPointer.arrayIndex(token, from, to);
                return index >= 0 && index < list.size() ? list.get((int) index) : null;
            }
            return null;
        });
        JsonPointerRefusal<Object> none = JsonPointerRefusal.of(
                (text, from, to, reason, index) -> null, (text, from, to, constraint, limit) -> null);
        JsonPointerParser<Object> pointers = JsonPointer.parser().reading(step, none).build();
        assertEquals("baz", pointers.parse("/foo/1", document));
        assertEquals(1, pointers.parse("/a~1b", document));
        assertEquals(null, pointers.parse("/foo/01", document));
        assertEquals(null, pointers.parse("/foo/~", document));
        assertSame(document, pointers.parse("", document));
        assertEquals("bar", pointers.parse("/0", List.of("bar")));
        JsonPointerParser<Object> fragments = JsonPointer.fragmentParser().reading(step, none).build();
        assertEquals("bar", fragments.parse("/foo/%30", document));
        byte[] octets = "#/foo/0".getBytes(StandardCharsets.US_ASCII);
        assertEquals("bar", fragments.parse(octets, 1, octets.length, document));
        assertEquals("bar", pointers.parse(octets, 1, octets.length, document));
        assertEquals("bar", pointers.parse("x/foo/0", 1, 7, document));
    }

    /** Every field of a parser and its builder's functions is final, so a parser built is immutable. */
    @Test
    void aParserIsImmutableByConstruction() {
        for (Field field : JsonPointerParser.class.getDeclaredFields()) {
            assertTrue(Modifier.isFinal(field.getModifiers()), field::toString);
        }
    }
}
