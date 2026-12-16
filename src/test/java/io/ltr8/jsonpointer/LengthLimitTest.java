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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The limits on a text's length: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds each form at its limits
 * and past them; what no case states is here.
 */
class LengthLimitTest {

    private static final String PAIR = "\uD83D\uDE00";

    private static String answer(Supplier<JsonPointer> parse) {
        try {
            return "read " + parse.get().tokens();
        } catch (JsonPointerSyntaxException e) {
            return e.reason() + " " + e.index();
        } catch (JsonPointerConstraintException e) {
            return e.constraint().name();
        }
    }

    /** The rule with no shortcut: the code points, a lone surrogate being one. */
    private static int points(String text) {
        return (int) text.codePoints().count();
    }

    /** Texts of every width of character, pointers and not, under lengths about their own. */
    @Test
    void everyTextIsHeldToItsCodePoints() {
        String[] pieces = {"a", "/", "~0", "~", "%41", "%", "é", "\u07FF", "\u0800", "€", "\uFFFF", PAIR, "\uD83D",
                "\uDE00"};
        List<JsonPointerParser<JsonPointer>> widest = List.of(JsonPointer.parser().maxLength(8_192).build(),
                JsonPointer.fragmentParser().maxLength(65_536).build());
        Random random = new Random(12);
        for (int i = 0; i < 40_000; i++) {
            StringBuilder written = new StringBuilder(random.nextInt(8) == 0 ? "" : "/");
            for (int n = random.nextInt(12); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? 3 : pieces.length)]);
            }
            String text = written.toString();
            boolean fragment = i % 2 == 0;
            int points = points(text);
            int max = Math.max(0, points + random.nextInt(-3, 4));
            int min = Math.clamp(points + random.nextInt(-3, 4), 0, max);
            JsonPointerParser<JsonPointer> parser = (fragment ? JsonPointer.fragmentParser() : JsonPointer.parser())
                    .minLength(min).maxLength(max).build();
            String expected = points < min ? "MIN_LENGTH" : points > max ? "MAX_LENGTH"
                    : answer(() -> widest.get(fragment ? 1 : 0).parse(text));
            String of = Quote.of(text) + ", " + points + " code points, min " + min + ", max " + max;
            assertEquals(expected, answer(() -> parser.parse(text)), of);
            assertEquals(expected.startsWith("read"), parser.tryParse(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected.startsWith("read"), parser.isValid(buffer, 1, 1 + text.length()), of);
            if (text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("\u20AC" + text + "\u20AC").getBytes(StandardCharsets.UTF_8);
                int end = octets.length - 3;
                assertEquals(points < min || points > max ? expected
                        : answer(() -> widest.get(fragment ? 1 : 0).parse(octets, 3, end)),
                        answer(() -> parser.parse(octets, 3, end)), of);
            }
        }
    }

    /** A {@code /} and then {@code repeated} over and over, to {@code length}, that counts how much of it was read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final String repeated;
        private long read;

        Watched(int length, String repeated) {
            this.length = length;
            this.repeated = repeated;
        }

        Watched(int length, char repeated) {
            this(length, String.valueOf(repeated));
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return index == 0 ? '/' : repeated.charAt((index - 1) % repeated.length());
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the limit was copied");
        }
    }

    /** A code point is at most two UTF-16 units, so a text of more than twice the limit is past it, unread. */
    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheLimit() {
        for (int past : new int[] {1, 1 << 20, Integer.MAX_VALUE - 2 * 8_192}) {
            for (String repeated : new String[] {"/", "a", "\uD800", "\uD83D\uDE00"}) {
                Watched text = new Watched(2 * 1_024 + past, repeated);
                assertFalse(JsonPointer.isValid(text));
                assertTrue(JsonPointer.tryParse(text).isEmpty());
                Watched fragment = new Watched(2 * 8_192 + past, repeated);
                assertFalse(JsonPointer.isValidFragment(fragment));
                assertTrue(JsonPointer.tryParseFragment(fragment).isEmpty());
                assertEquals(0, text.read + fragment.read);
            }
        }
    }

    /**
     * No text of up to its limit in UTF-16 units is read for the limit: the scan of a pointer reads the first character
     * twice, and a fragment's each once.
     */
    @Test
    void aTextOfUpToItsLimitInUnitsIsReadByTheScanAlone() {
        assertEquals(1_024 + 1, readToTake(false, new Watched(1_024, '\u20AC')));
        assertEquals(8_192, readToTake(true, new Watched(8_192, 'a')));
    }

    private static long readToTake(boolean fragment, Watched text) {
        assertTrue(options(fragment).build().isValid(text));
        return text.read;
    }

    /**
     * Between the limit and twice it in units, a text is read as far as tells whether enough of its units are pairs:
     * 2,048 units need 1,024 pairs, of which the first unit tells there are too few; 1,025 need one, which none of
     * the first 1,024 begins. 2,047 units under a limit of 1,023 need 1,024 pairs, more than half of them, so none is
     * read.
     */
    @Test
    void aTextIsCountedNoFurtherThanTells() {
        Watched twice = new Watched(2_048, 'a');
        assertFalse(JsonPointer.isValid(twice));
        assertEquals(1, twice.read);
        Watched past = new Watched(1_025, 'a');
        assertFalse(JsonPointer.isValid(past));
        assertEquals(1_024, past.read);
        Watched pairs = new Watched(2_047, "\uD83D\uDE00");
        assertFalse(JsonPointer.parser().maxLength(1_023).build().isValid(pairs));
        assertEquals(0, pairs.read);
        Watched within = new Watched(1_025, "\uD83D\uDE00");
        assertTrue(JsonPointer.isValid(within));
    }

    @Test
    void aRefusalStatesTheBoundInForce() {
        JsonPointerParser<JsonPointer> parser = JsonPointer.parser().minLength(3).maxLength(5).build();
        assertEquals("the text is longer than maxLength, 5 code points", message(() -> parser.parse("/abcde")));
        assertEquals("the text is shorter than minLength, 3 code points", message(() -> parser.parse("xx/abcde", 2, 4)));
        assertEquals("the text is shorter than minLength, 3 code points", message(() -> parser.parse("/\u20AC")));
        byte[] octets = "xx/abcde".getBytes(StandardCharsets.US_ASCII);
        assertEquals("the text is longer than maxLength, 5 code points", message(() -> parser.parse(octets, 2, 8)));
        String past = "a".repeat(1_025);
        assertEquals("the text is longer than maxLength, 1024 code points", message(() -> JsonPointer.parse(past)));
        assertEquals("the text is longer than maxLength, 8192 code points",
                message(() -> JsonPointer.parseFragment(past.repeat(8))));
    }

    @Test
    void aRefusalCarriesTheBoundInForceAsData() {
        JsonPointerParser<JsonPointer> parser = JsonPointer.parser().minLength(3).maxLength(5).build();
        assertEquals(5, refused(() -> parser.parse("/abcde")).bound());
        assertEquals(3, refused(() -> parser.parse("xx/abcde", 2, 4)).bound());
        assertEquals(5, refused(() -> parser.parse("xx/abcde".getBytes(StandardCharsets.US_ASCII), 2, 8)).bound());
        String past = "a".repeat(1_025);
        assertEquals(1_024, refused(() -> JsonPointer.parse(past)).bound());
        assertEquals(8_192, refused(() -> JsonPointer.parseFragment(past.repeat(8))).bound());
        JsonPointerRefusal<Object> told = JsonPointerRefusal.of((t, f, e, reason, index) -> reason,
                (t, f, e, constraint, bound) -> List.of(constraint, bound));
        assertEquals(List.of(JsonPointerConstraintException.Constraint.MAX_LENGTH, 7), JsonPointer.parser().maxLength(7)
                .reading(JsonPointerValue.of(() -> "", (value, token, from, to) -> value), told).build()
                .parse("/abcdefgh"));
    }

    private static JsonPointerConstraintException refused(Supplier<JsonPointer> parse) {
        return assertThrows(JsonPointerConstraintException.class, parse::get);
    }

    private static String message(Supplier<JsonPointer> parse) {
        return assertThrows(JsonPointerConstraintException.class, parse::get).getMessage();
    }

    @Test
    void optionsNoTextCouldMeetOrPastTheGreatestLimitAreRefused() {
        for (boolean fragment : new boolean[] {false, true}) {
            int limit = fragment ? 8_192 : 1_024;
            assertEquals("minLength is negative: -1", refused(options(fragment).minLength(-1)));
            assertEquals("maxLength is negative: -1", refused(options(fragment).maxLength(-1)));
            assertEquals("maxLength, " + (8 * limit + 1) + ", is greater than " + 8 * limit + ", the most it may be",
                    refused(options(fragment).maxLength(8 * limit + 1)));
            assertEquals("minLength, " + (limit + 1) + ", is greater than maxLength, " + limit,
                    refused(options(fragment).minLength(limit + 1)));
            assertEquals("minLength, 1, is greater than maxLength, 0",
                    refused(options(fragment).minLength(1).maxLength(0)));
            // judged together, so in either order, and the second of an option given twice
            JsonPointerParser<JsonPointer> exact = options(fragment).minLength(limit + 1).maxLength(5)
                    .maxLength(8 * limit).build();
            assertEquals(List.of(false, true), List.of(exact.isValid("/".repeat(limit)),
                    exact.isValid("/".repeat(limit + 1))));
        }
    }

    private static JsonPointerParser.Builder<JsonPointer> options(boolean fragment) {
        return fragment ? JsonPointer.fragmentParser() : JsonPointer.parser();
    }

    private static String refused(JsonPointerParser.Builder<JsonPointer> builder) {
        return assertThrows(IllegalArgumentException.class, builder::build).getMessage();
    }

    @Test
    void aMaximumOfNoneTakesTheEmptyPointerAlone() {
        for (boolean fragment : new boolean[] {false, true}) {
            JsonPointerParser<JsonPointer> none = options(fragment).maxLength(0).build();
            assertSame(JsonPointer.EMPTY, none.parse(""));
            assertSame(JsonPointer.EMPTY, none.parse("/a", 1, 1));
            assertEquals("MAX_LENGTH", answer(() -> none.parse("/")));
        }
    }

    /** A builder used again leaves the parser it made as it was. */
    @Test
    void aParserHoldsTheOptionsItWasBuiltWith() {
        JsonPointerParser.Builder<JsonPointer> builder = JsonPointer.parser().maxLength(2);
        JsonPointerParser<JsonPointer> two = builder.build();
        builder.maxLength(3).build();
        assertFalse(two.isValid("/ab"));
    }

    @Test
    void aPointerMadeOrWrittenHasNoLimit() {
        JsonPointer pointer = JsonPointer.of("a".repeat(70_000));
        assertEquals(70_001, pointer.text().length());
        assertEquals(70_001, pointer.fragmentOctets());
        assertEquals("MAX_LENGTH", answer(() -> JsonPointer.parser().maxLength(8_192).build().parse(pointer.text())));
        assertTrue(JsonPointer.isArrayIndex("1".repeat(70_000)));
    }

    @Test
    void theReadmeStatesTheLimits() throws IOException {
        List<String[]> rows = Files.readString(Path.of("README.md")).lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | At most |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(2, rows.size());
        for (boolean fragment : new boolean[] {false, true}) {
            String[] row = rows.get(fragment ? 1 : 0);
            assertTrue(row[1].strip().startsWith(fragment ? "a fragment" : "a pointer's text"), row[1]);
            int limit = number(row[2]);
            JsonPointerParser<JsonPointer> unset = options(fragment).build();
            assertTrue(unset.isValid("/".repeat(limit)));
            assertEquals("MAX_LENGTH", answer(() -> unset.parse("/".repeat(limit + 1))));
            int most = number(row[3]);
            assertTrue(options(fragment).maxLength(most).build().isValid("/".repeat(most)));
            refused(options(fragment).maxLength(most + 1));
        }
    }

    private static int number(String cell) {
        int number = Integer.parseInt(cell.strip().replace(",", ""));
        assertEquals(cell.strip(), String.format(Locale.ROOT, "%,d", number));
        return number;
    }

    @Test
    void theReadmesExampleDoesWhatItSays() throws IOException {
        String readme = Files.readString(Path.of("README.md"));
        assertTrue(readme.contains("JsonPointerParser<JsonPointer> longer = JsonPointer.parser().maxLength(4_096)"
                + ".build();"));
        assertTrue(readme.contains("JsonPointer deep = longer.parse(\"/definitions\".repeat(100)); "));
        assertTrue(readme.contains("// 1,200 code points, which JsonPointer.parse refuses"));
        String text = "/definitions".repeat(100);
        assertEquals(1_200, text.length());
        assertEquals(100, JsonPointer.parser().maxLength(4_096).build().parse(text).size());
        assertEquals("MAX_LENGTH", answer(() -> JsonPointer.parse(text)));
        assertTrue(readme.contains("JsonPointer.fragmentParser().maxLength(20_000).build()"));
        assertTrue(JsonPointer.fragmentParser().maxLength(20_000).build().isValid("/".repeat(20_000)));
    }
}
