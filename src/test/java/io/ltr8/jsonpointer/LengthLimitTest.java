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

    /** The rule with no shortcut: each code point's bytes, a lone surrogate being a code point of three. */
    private static int bytes(String text) {
        return text.codePoints().map(c -> c < 0x80 ? 1 : c < 0x800 ? 2 : c < 0x1_0000 ? 3 : 4).sum();
    }

    /** Texts of every width of character, pointers and not, under lengths about their own. */
    @Test
    void everyTextIsHeldToItsUtf8Bytes() {
        String[] pieces = {"a", "/", "~0", "~", "%41", "%", "é", "\u07FF", "\u0800", "€", "\uFFFF", PAIR, "\uD83D",
                "\uDE00"};
        JsonPointerParser[] widest = {JsonPointer.parser().maxLength(8_192).build(),
                JsonPointer.fragmentParser().maxLength(65_536).build()};
        Random random = new Random(12);
        for (int i = 0; i < 40_000; i++) {
            StringBuilder written = new StringBuilder(random.nextInt(8) == 0 ? "" : "/");
            for (int n = random.nextInt(12); n > 0; n--) {
                written.append(pieces[random.nextInt(i % 4 == 0 ? 3 : pieces.length)]);
            }
            String text = written.toString();
            boolean fragment = i % 2 == 0;
            int bytes = bytes(text);
            int max = Math.max(0, bytes + random.nextInt(-3, 4));
            int min = Math.clamp(bytes + random.nextInt(-3, 4), 0, max);
            JsonPointerParser parser = (fragment ? JsonPointer.fragmentParser() : JsonPointer.parser())
                    .minLength(min).maxLength(max).build();
            String expected = bytes < min ? "MIN_LENGTH" : bytes > max ? "MAX_LENGTH"
                    : answer(() -> widest[fragment ? 1 : 0].parse(text));
            String of = Quote.of(text) + ", " + bytes + " bytes, min " + min + ", max " + max;
            assertEquals(expected, answer(() -> parser.parse(text)), of);
            assertEquals(expected.startsWith("read"), parser.tryParse(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected.startsWith("read"), parser.isValid(buffer, 1, 1 + text.length()), of);
            if (text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("€" + text + "€").getBytes(StandardCharsets.UTF_8);
                assertEquals(bytes < min || bytes > max ? expected
                        : answer(() -> widest[fragment ? 1 : 0].parse(octets, 3, 3 + bytes)),
                        answer(() -> parser.parse(octets, 3, 3 + bytes)), of);
            }
        }
    }

    /** A {@code /} and one character repeated, to {@code length}, that counts how much of it was read. */
    private static final class Watched implements CharSequence {

        private final int length;
        private final char repeated;
        private long read;

        Watched(int length, char repeated) {
            this.length = length;
            this.repeated = repeated;
        }

        @Override
        public int length() {
            return length;
        }

        @Override
        public char charAt(int index) {
            read++;
            return index == 0 ? '/' : repeated;
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new AssertionError("a text past the limit was copied");
        }
    }

    @Test
    void noCharacterIsReadOfATextOfMoreThanTheLimit() {
        for (int past : new int[] {1, 1 << 20, Integer.MAX_VALUE - 8_192}) {
            for (char repeated : new char[] {'/', 'a', '\uD800'}) {
                Watched text = new Watched(1_024 + past, repeated);
                assertFalse(JsonPointer.isValid(text));
                assertTrue(JsonPointer.tryParse(text).isEmpty());
                Watched fragment = new Watched(8_192 + past, repeated);
                assertFalse(JsonPointer.isValidFragment(fragment));
                assertTrue(JsonPointer.tryParseFragment(fragment).isEmpty());
                assertEquals(0, text.read + fragment.read);
            }
        }
    }

    /** The scan of a pointer reads the first character twice. Past a third, a text is counted as far as tells. */
    @Test
    void aTextOfUpToAThirdOfItsLimitIsReadByTheScanAlone() {
        assertEquals(341 + 1, readToTake(false, 341, '€'));
        assertEquals(2_730, readToTake(true, 2_730, 'a'));
        assertEquals(1 + 342 + 1, readToTake(false, 342, 'a'));
        assertEquals(1_024 + 1_024 + 1, readToTake(false, 1_024, 'a'));
    }

    private static long readToTake(boolean fragment, int length, char repeated) {
        Watched text = new Watched(length, repeated);
        assertTrue(options(fragment).build().isValid(text));
        return text.read;
    }

    /** 1,023 characters and 3,067 bytes: two characters tell. */
    @Test
    void aTextIsCountedNoFurtherThanTheLimit() {
        Watched text = new Watched(1_023, '€');
        assertFalse(JsonPointer.isValid(text));
        assertEquals(2, text.read);
    }

    @Test
    void aRefusalStatesTheLimitInForceAndQuotesTheRange() {
        JsonPointerParser parser = JsonPointer.parser().minLength(3).maxLength(5).build();
        assertEquals("\"/abcde\" is longer than maxLength, 5 UTF-8 bytes", message(() -> parser.parse("/abcde")));
        assertEquals("\"/a\" is shorter than minLength, 3 UTF-8 bytes", message(() -> parser.parse("xx/abcde", 2, 4)));
        assertEquals("\"/€€\" is longer than maxLength, 5 UTF-8 bytes", message(() -> parser.parse("/€€")));
        byte[] octets = "xx/abcde".getBytes(StandardCharsets.US_ASCII);
        assertEquals("\"/abcde\" is longer than maxLength, 5 UTF-8 bytes", message(() -> parser.parse(octets, 2, 8)));
        String past = "a".repeat(1_025);
        assertEquals("\"" + "a".repeat(40) + "...\" is longer than maxLength, 1024 UTF-8 bytes",
                message(() -> JsonPointer.parse(past)));
        assertEquals("\"" + "a".repeat(40) + "...\" is longer than maxLength, 8192 UTF-8 bytes",
                message(() -> JsonPointer.parseFragment(past.repeat(8))));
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
            JsonPointerParser exact = options(fragment).minLength(limit + 1).maxLength(5).maxLength(8 * limit).build();
            assertEquals(List.of(false, true), List.of(exact.isValid("/".repeat(limit)),
                    exact.isValid("/".repeat(limit + 1))));
        }
    }

    private static JsonPointerParser.Builder options(boolean fragment) {
        return fragment ? JsonPointer.fragmentParser() : JsonPointer.parser();
    }

    private static String refused(JsonPointerParser.Builder builder) {
        return assertThrows(IllegalArgumentException.class, builder::build).getMessage();
    }

    @Test
    void aMaximumOfNoneTakesTheEmptyPointerAlone() {
        for (boolean fragment : new boolean[] {false, true}) {
            JsonPointerParser none = options(fragment).maxLength(0).build();
            assertSame(JsonPointer.EMPTY, none.parse(""));
            assertSame(JsonPointer.EMPTY, none.parse("/a", 1, 1));
            assertEquals("MAX_LENGTH", answer(() -> none.parse("/")));
        }
    }

    /** A builder used again leaves the parser it made as it was. */
    @Test
    void aParserHoldsTheOptionsItWasBuiltWith() {
        JsonPointerParser.Builder builder = JsonPointer.parser().maxLength(2);
        JsonPointerParser two = builder.build();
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
            JsonPointerParser unset = options(fragment).build();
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
        assertTrue(readme.contains("JsonPointerParser longer = JsonPointer.parser().maxLength(4_096).build();"));
        assertTrue(readme.contains("JsonPointer deep = longer.parse(\"/definitions\".repeat(100)); "));
        assertTrue(readme.contains("// 1,200 bytes, which JsonPointer.parse refuses"));
        String text = "/definitions".repeat(100);
        assertEquals(1_200, text.length());
        assertEquals(100, JsonPointer.parser().maxLength(4_096).build().parse(text).size());
        assertEquals("MAX_LENGTH", answer(() -> JsonPointer.parse(text)));
        assertTrue(readme.contains("JsonPointer.fragmentParser().maxLength(20_000).build()"));
        assertTrue(JsonPointer.fragmentParser().maxLength(20_000).build().isValid("/".repeat(20_000)));
    }
}
