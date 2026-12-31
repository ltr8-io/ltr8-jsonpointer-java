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
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerFormat.Form;
import io.ltr8.jsonpointer.JsonPointerFormat.ReadRefusal;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.unicode.units.Quote;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

/**
 * The bounds on a text's length: what is counted, that they come before every other refusal, that no more of a text is
 * read than tells, the options that set them, and that the README states them. The suite holds each form at its bounds
 * and past them; what no case states is here.
 */
class LengthBoundTest {

    private static final String PAIR = "\uD83D\uDE00";

    private static String answer(Supplier<JsonPointer> read) {
        try {
            return "read " + read.get().tokens();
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
        List<JsonPointerFormat> widest = List.of(JsonPointerFormat.builder().maxLength(8_192).build(),
                JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(65_536).build());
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
            JsonPointerFormat format = options(fragment).minLength(min).maxLength(max).build();
            String expected = points < min ? "MIN_LENGTH" : points > max ? "MAX_LENGTH"
                    : answer(() -> widest.get(fragment ? 1 : 0).readJsonPointer(text));
            String of = Quote.of(text) + ", " + points + " code points, min " + min + ", max " + max;
            assertEquals(expected, answer(() -> format.readJsonPointer(text)), of);
            assertEquals(expected.startsWith("read"), format.tryReadJsonPointer(text).isPresent(), of);
            // beside each end, the other half of a pair the text may begin or end with half of
            String buffer = "\uD83D" + text + "\uDE00";
            assertEquals(expected.startsWith("read"), format.isValid(buffer, 1, 1 + text.length()), of);
            if (text.codePoints().noneMatch(c -> c >= 0xD800 && c < 0xE000)) {
                byte[] octets = ("\u20AC" + text + "\u20AC").getBytes(StandardCharsets.UTF_8);
                int end = octets.length - 3;
                assertEquals(points < min || points > max ? expected
                        : answer(() -> widest.get(fragment ? 1 : 0).readJsonPointer(octets, 3, end)),
                        answer(() -> format.readJsonPointer(octets, 3, end)), of);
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
            throw new AssertionError("a text past the bound was copied");
        }
    }

    /** A code point is at most two UTF-16 units, so a text of more than twice the bound is past it, unread. */
    @Test
    void noCharacterIsReadOfATextOfMoreThanTwiceTheBound() {
        for (int past : new int[] {1, 1 << 20, Integer.MAX_VALUE - 2 * 8_192}) {
            for (String repeated : new String[] {"/", "a", "\uD800", "\uD83D\uDE00"}) {
                Watched text = new Watched(2 * 1_024 + past, repeated);
                assertFalse(STANDARD.isValid(text));
                assertTrue(STANDARD.tryReadJsonPointer(text).isEmpty());
                Watched fragment = new Watched(2 * 8_192 + past, repeated);
                assertFalse(FRAGMENT.isValid(fragment));
                assertTrue(FRAGMENT.tryReadJsonPointer(fragment).isEmpty());
                assertEquals(0, text.read + fragment.read);
            }
        }
    }

    /**
     * No text of up to its bound in UTF-16 units is read for the bound: the scan of a pointer reads the first character
     * twice, and a fragment's each once.
     */
    @Test
    void aTextOfUpToItsBoundInUnitsIsReadByTheScanAlone() {
        assertEquals(1_024 + 1, readToTake(false, new Watched(1_024, '\u20AC')));
        assertEquals(8_192, readToTake(true, new Watched(8_192, 'a')));
    }

    private static long readToTake(boolean fragment, Watched text) {
        assertTrue(options(fragment).build().isValid(text));
        return text.read;
    }

    /**
     * Between the bound and twice it in units, a text is read as far as tells whether enough of its units are pairs:
     * 2,048 units need 1,024 pairs, of which the first unit tells there are too few; 1,025 need one, which none of
     * the first 1,024 begins. 2,047 units under a bound of 1,023 need 1,024 pairs, more than half of them, so none is
     * read.
     */
    @Test
    void aTextIsCountedNoFurtherThanTells() {
        Watched twice = new Watched(2_048, 'a');
        assertFalse(STANDARD.isValid(twice));
        assertEquals(1, twice.read);
        Watched past = new Watched(1_025, 'a');
        assertFalse(STANDARD.isValid(past));
        assertEquals(1_024, past.read);
        Watched pairs = new Watched(2_047, "\uD83D\uDE00");
        assertFalse(JsonPointerFormat.builder().maxLength(1_023).build().isValid(pairs));
        assertEquals(0, pairs.read);
        Watched within = new Watched(1_025, "\uD83D\uDE00");
        assertTrue(STANDARD.isValid(within));
    }

    @Test
    void aRefusalStatesTheBoundInForce() {
        JsonPointerFormat format = JsonPointerFormat.builder().minLength(3).maxLength(5).build();
        assertEquals("the text is longer than maxLength, 5 code points", message(() -> format.readJsonPointer("/abcde")));
        assertEquals("the text is shorter than minLength, 3 code points",
                message(() -> format.readJsonPointer("xx/abcde", 2, 4)));
        assertEquals("the text is shorter than minLength, 3 code points", message(() -> format.readJsonPointer("/\u20AC")));
        byte[] octets = "xx/abcde".getBytes(StandardCharsets.US_ASCII);
        assertEquals("the text is longer than maxLength, 5 code points",
                message(() -> format.readJsonPointer(octets, 2, 8)));
        String past = "a".repeat(1_025);
        assertEquals("the text is longer than maxLength, 1024 code points", message(() -> STANDARD.readJsonPointer(past)));
        assertEquals("the text is longer than maxLength, 8192 code points",
                message(() -> FRAGMENT.readJsonPointer(past.repeat(8))));
    }

    @Test
    void aRefusalCarriesTheBoundInForceAsData() {
        JsonPointerFormat format = JsonPointerFormat.builder().minLength(3).maxLength(5).build();
        assertEquals(5, refused(() -> format.readJsonPointer("/abcde")).bound());
        assertEquals(3, refused(() -> format.readJsonPointer("xx/abcde", 2, 4)).bound());
        assertEquals(5, refused(() -> format.readJsonPointer("xx/abcde".getBytes(StandardCharsets.US_ASCII), 2, 8)).bound());
        String past = "a".repeat(1_025);
        assertEquals(1_024, refused(() -> STANDARD.readJsonPointer(past)).bound());
        assertEquals(8_192, refused(() -> FRAGMENT.readJsonPointer(past.repeat(8))).bound());
        List<Object> told = new ArrayList<>();
        ReadRefusal telling = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                told.add(reason);
                return new IllegalStateException();
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                told.addAll(List.of(constraint, bound));
                return new IllegalStateException();
            }
        };
        assertThrows(IllegalStateException.class, () -> JsonPointerFormat.builder().maxLength(7).readRefusal(telling)
                .build().readValue("/abcdefgh", JsonPointerValue.of(() -> "", (value, token, from, to) -> value)));
        assertEquals(List.of(Constraint.MAX_LENGTH, 7L), told);
    }

    private static JsonPointerConstraintException refused(Supplier<JsonPointer> read) {
        return assertThrows(JsonPointerConstraintException.class, read::get);
    }

    private static String message(Supplier<JsonPointer> read) {
        return assertThrows(JsonPointerConstraintException.class, read::get).getMessage();
    }

    @Test
    void optionsNoTextCouldMeetOrPastTheGreatestBoundAreRefused() {
        for (boolean fragment : new boolean[] {false, true}) {
            int bound = fragment ? 8_192 : 1_024;
            assertEquals("minLength is negative: -1", refused(options(fragment).minLength(-1)));
            assertEquals("maxLength is negative: -1", refused(options(fragment).maxLength(-1)));
            assertEquals("maxLength, " + (8 * bound + 1) + ", is greater than " + 8 * bound + ", the most it may be",
                    refused(options(fragment).maxLength(8 * bound + 1)));
            assertEquals("minLength, " + (bound + 1) + ", is greater than maxLength, " + bound,
                    refused(options(fragment).minLength(bound + 1)));
            assertEquals("minLength, 1, is greater than maxLength, 0",
                    refused(options(fragment).minLength(1).maxLength(0)));
            // judged together, so in either order, and the second of an option given twice
            JsonPointerFormat exact = options(fragment).minLength(bound + 1).maxLength(5)
                    .maxLength(8 * bound).build();
            assertEquals(List.of(false, true), List.of(exact.isValid("/".repeat(bound)),
                    exact.isValid("/".repeat(bound + 1))));
        }
    }

    private static JsonPointerFormat.Builder options(boolean fragment) {
        return fragment ? JsonPointerFormat.builder().form(Form.FRAGMENT) : JsonPointerFormat.builder();
    }

    private static String refused(JsonPointerFormat.Builder builder) {
        return assertThrows(IllegalArgumentException.class, builder::build).getMessage();
    }

    @Test
    void aMaximumOfNoneTakesTheEmptyPointerAlone() {
        for (boolean fragment : new boolean[] {false, true}) {
            JsonPointerFormat none = options(fragment).maxLength(0).build();
            assertSame(JsonPointer.EMPTY, none.readJsonPointer(""));
            assertSame(JsonPointer.EMPTY, none.readJsonPointer("/a", 1, 1));
            assertEquals("MAX_LENGTH", answer(() -> none.readJsonPointer("/")));
        }
    }

    /** A builder used again leaves the format it made as it was. */
    @Test
    void aFormatHoldsTheOptionsItWasBuiltWith() {
        JsonPointerFormat.Builder builder = JsonPointerFormat.builder().maxLength(2);
        JsonPointerFormat two = builder.build();
        builder.maxLength(3).build();
        assertFalse(two.isValid("/ab"));
    }

    /** A pointer made from its tokens, and its two forms, have no bound; a format's write holds the format's. */
    @Test
    void aPointerMadeHasNoBoundAndAWriteHoldsTheFormats() {
        JsonPointer pointer = JsonPointer.of("a".repeat(70_000));
        assertEquals(70_001, pointer.text().length());
        assertEquals(70_001, pointer.fragmentOctets());
        assertEquals(70_001, pointer.fragment().length());
        JsonPointerFormat widest = JsonPointerFormat.builder().maxLength(8_192).build();
        assertEquals("MAX_LENGTH", answer(() -> widest.readJsonPointer(pointer.text())));
        StringBuilder out = new StringBuilder();
        JsonPointerConstraintException refused = assertThrows(JsonPointerConstraintException.class,
                () -> widest.write(out, pointer));
        assertEquals(List.of(Constraint.MAX_LENGTH, 8_192L), List.of(refused.constraint(), refused.bound()));
        assertEquals(0, out.length());
        assertFalse(widest.isWritable(pointer));
        assertTrue(JsonPointer.isArrayIndex("1".repeat(70_000)));
    }

    @Test
    void theReadmeStatesTheBounds() throws IOException {
        List<String[]> rows = Files.readString(Path.of("README.md")).lines()
                .dropWhile(line -> !line.startsWith("| What is read | Default `maxLength` | At most |")).skip(2)
                .takeWhile(line -> line.startsWith("|")).map(row -> row.split("\\|")).toList();
        assertEquals(2, rows.size());
        for (boolean fragment : new boolean[] {false, true}) {
            String[] row = rows.get(fragment ? 1 : 0);
            assertTrue(row[1].strip().startsWith(fragment ? "a fragment" : "a pointer's text"), row[1]);
            int bound = number(row[2]);
            JsonPointerFormat unset = options(fragment).build();
            assertTrue(unset.isValid("/".repeat(bound)));
            assertEquals("MAX_LENGTH", answer(() -> unset.readJsonPointer("/".repeat(bound + 1))));
            int most = number(row[3]);
            assertEquals(most, unset.maxLengthCeiling(), "the format answers the table's greatest bound");
            assertTrue(options(fragment).maxLength(most).build().isValid("/".repeat(most)));
            refused(options(fragment).maxLength(most + 1));
        }
    }

    /**
     * The format answers its ceiling by its form, whatever its {@code maxLength}; the builder takes it and refuses one
     * more; and a text of one code point more, under a {@code maxLength} at the ceiling, is refused for
     * {@code MAX_LENGTH} with the ceiling as its bound, by a read of text, of octets and by a write.
     */
    @Test
    void aFormatAnswersItsCeilingWhichTheBuilderTakesAndATextPastItIsRefusedWithIt() {
        assertEquals(8_192L, STANDARD.maxLengthCeiling());
        assertEquals(65_536L, FRAGMENT.maxLengthCeiling());
        for (Form form : Form.values()) {
            long ceiling = form == Form.FRAGMENT ? 65_536 : 8_192;
            assertEquals(ceiling, JsonPointerFormat.builder().form(form).build().maxLengthCeiling(), form.name());
            assertEquals(ceiling, JsonPointerFormat.builder().form(form).maxLength(0).build().maxLengthCeiling(),
                    "the ceiling is the form's, and not the option in force");
            JsonPointerFormat widest = JsonPointerFormat.builder().form(form).maxLength(ceiling).build();
            assertEquals(List.of(ceiling, ceiling), List.of(widest.maxLength(), widest.maxLengthCeiling()));
            assertThrows(IllegalArgumentException.class,
                    () -> JsonPointerFormat.builder().form(form).maxLength(widest.maxLengthCeiling() + 1).build());
            assertTrue(widest.isValid("/".repeat((int) ceiling)));
            String past = "/".repeat((int) ceiling + 1);
            byte[] octets = past.getBytes(StandardCharsets.US_ASCII);
            for (Supplier<Object> refused : List.<Supplier<Object>>of(() -> widest.readJsonPointer(past),
                    () -> widest.readJsonPointer(octets, 0, octets.length), () -> {
                        widest.write(new StringBuilder(), past);
                        return null;
                    })) {
                JsonPointerConstraintException e = assertThrows(JsonPointerConstraintException.class, refused::get);
                assertEquals(Constraint.MAX_LENGTH, e.constraint(), form.name());
                assertEquals(widest.maxLengthCeiling(), e.bound(), form.name());
                assertEquals(ceiling + 1, e.count(), form.name());
            }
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
        assertTrue(readme.contains("JsonPointerFormat longer = JsonPointerFormat.builder().maxLength(4_096).build();"));
        assertTrue(readme.contains("JsonPointer deep = longer.readJsonPointer(\"/definitions\".repeat(100));"));
        assertTrue(readme.contains("// 1,200 code points, which STANDARD refuses"));
        String text = "/definitions".repeat(100);
        assertEquals(1_200, text.length());
        assertEquals(100, JsonPointerFormat.builder().maxLength(4_096).build().readJsonPointer(text).size());
        assertEquals("MAX_LENGTH", answer(() -> STANDARD.readJsonPointer(text)));
        assertTrue(readme.contains("JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(20_000).build()"));
        assertTrue(options(true).maxLength(20_000).build().isValid("/".repeat(20_000)));
    }

    /** What a caller's refusal is handed of a length: the constraint, the count and the bound. */
    private record Handed(Constraint constraint, long count, long bound) {
    }

    /** What a caller's refusal throws, holding what it was handed. */
    private static final class Held extends RuntimeException {
        final Handed handed;

        Held(Handed handed) {
            super(null, null, false, false);
            this.handed = handed;
        }
    }

    private static final ReadRefusal HELD_READ = new ReadRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return new IllegalStateException("a text refused for its length was refused for its syntax");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint, long count, long bound) {
            return new Held(new Handed(constraint, count, bound));
        }
    };

    private static final JsonPointerFormat.WriteRefusal HELD_WRITE = new JsonPointerFormat.WriteRefusal() {
        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            return new IllegalStateException("a text refused for its length was refused for its syntax");
        }

        @Override
        public RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound) {
            return new Held(new Handed(constraint, count, bound));
        }

        @Override
        public RuntimeException unwritable(JsonPointerFormat format, JsonPointerTextException.Reason reason) {
            return new IllegalStateException("a text refused for its length was refused as unwritable");
        }
    };

    /**
     * The one refusal of {@code call}, of a format of {@code builder}'s options, by the library's exception and by a
     * caller's refusals, each held to the constraint, the count and the bound.
     */
    private static void refusedWith(String what, JsonPointerFormat.Builder builder,
            java.util.function.Consumer<JsonPointerFormat> call, Constraint constraint, long count, long bound) {
        JsonPointerFormat thrown = builder.build();
        JsonPointerConstraintException e = assertThrows(JsonPointerConstraintException.class, () -> call.accept(thrown),
                what);
        assertEquals(new Handed(constraint, count, bound), new Handed(e.constraint(), e.count(), e.bound()), what);
        JsonPointerFormat caller = builder.readRefusal(HELD_READ).writeRefusal(HELD_WRITE).build();
        Held held = assertThrows(Held.class, () -> call.accept(caller), what + ", by a caller's refusal");
        assertEquals(new Handed(e.constraint(), e.count(), e.bound()), held.handed, what + ", by a caller's refusal");
    }

    /**
     * A refusal for a length carries the code points of its text as its count: of the text read, whole, of a range and
     * of octets, a lone surrogate and each maximal subpart of an ill-formed sequence one; and of the text a write of a
     * pointer, of tokens or of a text would have written, in its form. The library's exception and a caller's refusal
     * are handed the same count and bound.
     */
    @Test
    void aLengthRefusalCarriesTheCountOfItsText() {
        String wide = "/" + PAIR + PAIR + PAIR;
        String buffer = "x" + wide + "y";
        Supplier<JsonPointerFormat.Builder> three = () -> JsonPointerFormat.builder().maxLength(3);
        refusedWith("a read", three.get(), f -> f.readJsonPointer(wide), Constraint.MAX_LENGTH, 4, 3);
        refusedWith("a ranged read", three.get(), f -> f.readJsonPointer(buffer, 1, 1 + wide.length()),
                Constraint.MAX_LENGTH, 4, 3);
        byte[] octets = ("x" + wide).getBytes(StandardCharsets.UTF_8);
        refusedWith("an octets read", three.get(), f -> f.readJsonPointer(octets, 1, octets.length),
                Constraint.MAX_LENGTH, 4, 3);
        refusedWith("a read of a lone surrogate", three.get(), f -> f.readJsonPointer("/a\uD800b"),
                Constraint.MAX_LENGTH, 4, 3);
        byte[] cut = {'/', (byte) 0xE2, (byte) 0x82, 'a'};
        refusedWith("an octets read of a sequence cut short", JsonPointerFormat.builder().maxLength(2),
                f -> f.readJsonPointer(cut, 0, cut.length), Constraint.MAX_LENGTH, 3, 2);
        refusedWith("a read under a minLength", JsonPointerFormat.builder().minLength(10),
                f -> f.readValue("/" + PAIR, JsonPointerValue.pointer()), Constraint.MIN_LENGTH, 2, 10);
        refusedWith("a read of a fragment", JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(12),
                f -> f.readJsonPointer("/%F0%9F%98%80"), Constraint.MAX_LENGTH, 13, 12);
        JsonPointer pointer = JsonPointer.of(PAIR + PAIR + PAIR);
        refusedWith("a write of a pointer", three.get(), f -> f.write(new StringBuilder(), pointer),
                Constraint.MAX_LENGTH, 4, 3);
        refusedWith("a write of a pointer into octets", three.get(), f -> f.write(new byte[64], 0, pointer),
                Constraint.MAX_LENGTH, 4, 3);
        refusedWith("a write of tokens", three.get(), f -> f.write(new StringBuilder(), pointer.tokens()),
                Constraint.MAX_LENGTH, 4, 3);
        refusedWith("a write of a text", three.get(), f -> f.write(new StringBuilder(), wide), Constraint.MAX_LENGTH,
                4, 3);
        Supplier<JsonPointerFormat.Builder> fragment = () -> JsonPointerFormat.builder().form(Form.FRAGMENT)
                .maxLength(12);
        JsonPointer one = JsonPointer.of(PAIR);
        refusedWith("a write of a fragment", fragment.get(), f -> f.write(new StringBuilder(), one),
                Constraint.MAX_LENGTH, 13, 12);
        refusedWith("a write of a fragment into octets", fragment.get(), f -> f.write(new byte[64], 0, one),
                Constraint.MAX_LENGTH, 13, 12);
        refusedWith("a write of a fragment's tokens", fragment.get(), f -> f.write(new StringBuilder(), one.tokens()),
                Constraint.MAX_LENGTH, 13, 12);
        refusedWith("a write of a fragment's text", fragment.get(), f -> f.write(new StringBuilder(), "/%F0%9F%98%80"),
                Constraint.MAX_LENGTH, 13, 12);
        refusedWith("a write of a fragment under a minLength", JsonPointerFormat.builder().form(Form.FRAGMENT)
                .minLength(14), f -> f.write(new StringBuilder(), one), Constraint.MIN_LENGTH, 13, 14);
        refusedWith("a write of a pointer read from a fragment, as a pointer", JsonPointerFormat.builder()
                .minLength(3), f -> f.write(new StringBuilder(), FRAGMENT.readJsonPointer("/%F0%9F%98%80")),
                Constraint.MIN_LENGTH, 2, 3);
    }
}
