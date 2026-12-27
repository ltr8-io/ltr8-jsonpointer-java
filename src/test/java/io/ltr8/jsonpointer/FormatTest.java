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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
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
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** A {@link JsonPointerFormat}'s reads and writes, under several sets of options, against each other. */
class FormatTest {

    private static final int CASES = 5_000;

    /** Formats of each form, of the default bounds, of tight ones that refuse many a pointer, and of the widest. */
    private static final List<JsonPointerFormat> FORMATS = List.of(JsonPointerFormat.STANDARD,
            JsonPointerFormat.FRAGMENT, JsonPointerFormat.builder().maxLength(12).build(),
            JsonPointerFormat.builder().minLength(6).maxLength(30).build(),
            JsonPointerFormat.builder().form(Form.FRAGMENT).minLength(9).maxLength(40).build(),
            JsonPointerFormat.builder().maxLength(8_192).build(),
            JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(0).build());

    /** The exception a test's refusal answers, holding what it was told. */
    static final class Answered extends RuntimeException {

        /** This, holding the format that refused, which a refusal is handed beside what it was told. */
        Answered by(JsonPointerFormat refusing) {
            format = refusing;
            return this;
        }

        /** This, holding the very sequence the refusal was handed. */
        Answered of(CharSequence handed) {
            sequence = handed;
            return this;
        }


        final Object[] told;
        JsonPointerFormat format;
        CharSequence sequence;

        Answered(Object... told) {
            super(null, null, false, false);
            this.told = told;
        }
    }

    private static final ReadRefusal TOLD_READ = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return new Answered(text.toString(), from, to, reason, index).by(format).of(text);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint, long count, long bound) {
            return new Answered(text.toString(), from, to, constraint, count, bound).by(format).of(text);
        }
    };

    private static final WriteRefusal TOLD_WRITE = new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            return new Answered(text.toString(), reason, index).by(format).of(text);
        }

        @Override
        public RuntimeException unwritable(JsonPointerFormat format, JsonPointerTextException.Reason reason) {
            return new Answered(reason).by(format);
        }

        @Override
        public RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound) {
            return new Answered(constraint, count, bound).by(format);
        }
    };

    private static List<String> tokens(Random random) {
        List<String> tokens = new ArrayList<>();
        for (int count = random.nextInt(5); count > 0; count--) {
            tokens.add(RoundTripFuzzTest.token(random));
        }
        return tokens;
    }

    /** The text {@code pointer} has in {@code format}'s form, whatever its length. */
    private static String text(JsonPointerFormat format, JsonPointer pointer) {
        return format.form() == Form.FRAGMENT ? pointer.fragment() : pointer.text();
    }

    /**
     * Every write is the text a read of the same format gives back as the same pointer, or refused where that read
     * refuses the text, for the same constraint and bound, and then appends and writes nothing.
     */
    @Test
    void aWriteIsReadBackOrRefusedAsTheReadRefusesItsText() {
        Random random = new Random(6901);
        for (int i = 0; i < CASES; i++) {
            JsonPointer pointer = JsonPointer.of(tokens(random));
            for (JsonPointerFormat format : FORMATS) {
                String text = text(format, pointer);
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                StringBuilder sink = new StringBuilder("x");
                byte[] into = new byte[octets.length + 2];
                boolean writable = format.isWritable(pointer);
                assertEquals(writable, format.isWritable(pointer.tokens()), text);
                if (format.isValid(text)) {
                    assertTrue(writable, text);
                    format.write(sink, pointer);
                    assertEquals("x" + text, sink.toString());
                    assertEquals(pointer, format.readJsonPointer(sink, 1, sink.length()), text);
                    sink.setLength(1);
                    format.write(sink, pointer.tokens());
                    assertEquals("x" + text, sink.toString());
                    sink.setLength(1);
                    format.write(sink, text);
                    assertEquals("x" + text, sink.toString());
                    assertEquals(1 + octets.length, format.write(into, 1, pointer));
                    assertArrayEquals(octets, Arrays.copyOfRange(into, 1, 1 + octets.length), text);
                    assertEquals(pointer, format.readJsonPointer(into, 1, 1 + octets.length), text);
                    assertSame(text, format.readString(text));
                } else {
                    JsonPointerConstraintException read = assertThrows(JsonPointerConstraintException.class,
                            () -> format.readJsonPointer(text), text);
                    assertFalse(writable, text);
                    for (Runnable write : List.<Runnable>of(() -> format.write(sink, pointer),
                            () -> format.write(sink, pointer.tokens()), () -> format.write(sink, text),
                            () -> format.write(into, 1, pointer))) {
                        JsonPointerConstraintException refused = assertThrows(JsonPointerConstraintException.class,
                                write::run, text);
                        assertEquals(read.constraint(), refused.constraint());
                        assertEquals(read.bound(), refused.bound());
                    }
                    assertEquals("x", sink.toString(), "a refused write appends nothing");
                    assertArrayEquals(new byte[into.length], into, "a refused write writes nothing");
                }
            }
        }
    }

    /**
     * Every index is into the text as given, from its start and not from the range's: in either form, over a sequence
     * and over octets, in a read of a pointer, of the text as given and of a value from a start. A write of a
     * {@code String} is given no range, and its index is from the string's start.
     */
    @Test
    void everyIndexIsIntoTheTextAsGivenAndNotFromTheRange() {
        Map<String, List<Object>> fragments = Map.of("doc#/a/b%2g", List.of(Reason.PERCENT, 8),
                "doc#/a/b%7E2", List.of(Reason.ESCAPE, 8), "doc#/a/b%C3", List.of(Reason.ENCODING, 8),
                "doc#/a/b c", List.of(Reason.CHARACTER, 8));
        Map<String, List<Object>> texts = Map.of("doc#/a/b~2", List.of(Reason.ESCAPE, 8),
                "doc#/a/b~", List.of(Reason.ESCAPE, 8), "doc#a/b", List.of(Reason.START, 4));
        for (Map.Entry<JsonPointerFormat, Map<String, List<Object>>> form : Map.of(JsonPointerFormat.FRAGMENT,
                fragments, JsonPointerFormat.STANDARD, texts).entrySet()) {
            JsonPointerFormat format = form.getKey();
            for (Map.Entry<String, List<Object>> refused : form.getValue().entrySet()) {
                String text = refused.getKey();
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                int to = text.length();
                for (Executable read : List.<Executable>of(() -> format.readJsonPointer(text, 4, to),
                        () -> format.readJsonPointer(octets, 4, octets.length), () -> format.readString(text, 4, to),
                        () -> format.readString(octets, 4, octets.length),
                        () -> format.readValue(text, 4, to, JsonPointer.of("x"), JsonPointerValue.pointer()),
                        () -> format.readValue(octets, 4, octets.length, JsonPointer.of("x"),
                                JsonPointerValue.pointer()))) {
                    JsonPointerSyntaxException e = assertThrows(JsonPointerSyntaxException.class, read, text);
                    assertEquals(refused.getValue(), List.of(e.reason(), e.index()), text);
                }
                JsonPointerSyntaxException written = assertThrows(JsonPointerSyntaxException.class,
                        () -> format.write(new StringBuilder(), text.substring(4)), text);
                assertEquals(List.of(refused.getValue().get(0), (int) refused.getValue().get(1) - 4),
                        List.of(written.reason(), written.index()), text);
            }
        }
    }

    /** {@code text} with some of its ASCII characters percent-encoded, in either case, which a fragment reads alike. */
    private static String spelled(String text, Random random) {
        StringBuilder spelled = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c < 0x80 && c != '%' && random.nextInt(3) == 0) {
                String hex = String.format("%02X", (int) c);
                spelled.append('%').append(random.nextBoolean() ? hex : hex.toLowerCase(java.util.Locale.ROOT));
            } else {
                spelled.append(c);
            }
        }
        return spelled.toString();
    }

    /**
     * The write rule: a pointer a format reads is one it writes, read back the same, and {@code isWritable} answers
     * true of it, for every option but a bound on the text's length. It holds of every text in the text form, which
     * has one spelling of a pointer. In the fragment form it parts exactly where the fragment is written in fewer code
     * points than the {@code minLength} it was read under, its fewest encodings being shorter than the encodings read:
     * {@code /%61} is read under a {@code minLength} of 4, and its pointer is written {@code /a}, which the read would
     * refuse.
     */
    @Test
    void aPointerReadIsWrittenSaveAFragmentWrittenShorterThanItsMinLength() {
        JsonPointerFormat atLeastFour = JsonPointerFormat.builder().form(Form.FRAGMENT).minLength(4).build();
        JsonPointer a = atLeastFour.readJsonPointer("/%61");
        assertEquals(JsonPointer.of("a"), a);
        assertFalse(atLeastFour.isWritable(a));
        JsonPointerConstraintException refused = assertThrows(JsonPointerConstraintException.class,
                () -> atLeastFour.write(new StringBuilder(), a));
        assertEquals(List.of(Constraint.MIN_LENGTH, 4L), List.of(refused.constraint(), refused.bound()));
        Random random = new Random(9485);
        int broken = 0;
        for (int i = 0; i < CASES; i++) {
            JsonPointer pointer = JsonPointer.of(tokens(random));
            for (JsonPointerFormat format : FORMATS) {
                String text = format.form() == Form.FRAGMENT ? spelled(text(format, pointer), random)
                        : text(format, pointer);
                Optional<JsonPointer> read = format.tryReadJsonPointer(text);
                if (read.isEmpty()) {
                    continue;
                }
                JsonPointer value = read.get();
                String written = text(format, value);
                boolean writable = format.isWritable(value);
                assertEquals(writable, format.isWritable(value.tokens()), text);
                if (writable) {
                    StringBuilder sink = new StringBuilder();
                    format.write(sink, value);
                    assertEquals(written, sink.toString(), text);
                    assertEquals(value, format.readJsonPointer(sink), text);
                    continue;
                }
                broken++;
                assertEquals(Form.FRAGMENT, format.form(), text);
                assertTrue(written.codePointCount(0, written.length()) < format.minLength(), text);
                assertTrue(written.length() < text.length(), text);
                assertEquals(Constraint.MIN_LENGTH, assertThrows(JsonPointerConstraintException.class,
                        () -> format.write(new StringBuilder(), value), text).constraint());
            }
        }
        assertTrue(broken > 0, "the fragment's break is found among the texts generated");
    }

    /** A pointer has one text, so the text form writes what it reads; a fragment is written in its fewest encodings. */
    @Test
    void theFragmentIsWrittenInItsFewestEncodingsInUpperCaseAndTheTextAsItIs() {
        JsonPointer read = JsonPointerFormat.FRAGMENT.readJsonPointer("/%61%7e01b/c%2fd/%c3%a9");
        assertEquals(JsonPointer.of("a~1b", "c", "d", "é"), read);
        StringBuilder sink = new StringBuilder();
        JsonPointerFormat.FRAGMENT.write(sink, JsonPointer.of("a b", "~/", "é", "\uD83D\uDE00", "%"));
        assertEquals("/a%20b/~0~1/%C3%A9/%F0%9F%98%80/%25", sink.toString());
        sink.setLength(0);
        JsonPointerFormat.FRAGMENT.write(sink, read);
        assertEquals(read, JsonPointerFormat.FRAGMENT.readJsonPointer(sink));
        sink.setLength(0);
        JsonPointerFormat.STANDARD.write(sink, JsonPointer.of("a/b", "m~n", ""));
        assertEquals("/a~1b/m~0n/", sink.toString());
    }

    /** A {@code String} is kept as given: every option judges it, its spelling is its own, and its write appends it. */
    @Test
    void theTextAsGivenIsJudgedByEveryOptionAndKept() {
        JsonPointerFormat tight = JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(10).readRefusal(TOLD_READ)
                .writeRefusal(TOLD_WRITE).build();
        assertEquals("/%61%7e%30", tight.readString("/%61%7e%30"));
        assertEquals("/%61", tight.readString("x/%61y", 1, 5));
        assertEquals("/%61", tight.readString("x/%61y".getBytes(StandardCharsets.US_ASCII), 1, 5));
        assertEquals("/é", JsonPointerFormat.STANDARD.readString("/é".getBytes(StandardCharsets.UTF_8), 0, 3));
        assertEquals(Optional.of("/a"), tight.tryReadString(new StringBuilder("/a")));
        assertEquals(Optional.empty(), tight.tryReadString("/%6"));
        assertEquals(Optional.empty(), tight.tryReadString("/".repeat(11)));
        assertEquals(List.of("/%6", 0, 3, Reason.PERCENT, 1),
                List.of(assertThrows(Answered.class, () -> tight.readString("/%6")).told));
        StringBuilder sink = new StringBuilder("x");
        tight.write(sink, "/%61%7e%30");
        assertEquals("x/%61%7e%30", sink.toString());
        assertEquals(List.of("/%6", Reason.PERCENT, 1),
                List.of(assertThrows(Answered.class, () -> tight.write(sink, "/%6")).told));
        String longer = "/".repeat(11);
        Object[] told = assertThrows(Answered.class, () -> tight.write(sink, longer)).told;
        assertEquals(List.of(Constraint.MAX_LENGTH, 11L, 10L), List.of(told), "a length is handed no text");
        assertEquals("x/%61%7e%30", sink.toString());
    }

    /**
     * Every count a {@code length} refusal is handed is of code points, of a text with surrogate pairs in it, whose
     * UTF-16 units and octets are more: each read and each write, of text and of octets, short and long, in both forms.
     */
    @Test
    void everyCountHandedIsOfCodePointsWhereverASurrogatePairIs() {
        String face = "\uD83D\uDE00";
        String pair = "/" + face + face;
        String seven = "/" + face.repeat(6);
        for (Form form : Form.values()) {
            JsonPointerFormat format = JsonPointerFormat.builder().form(form).minLength(4).maxLength(6)
                    .readRefusal(TOLD_READ).writeRefusal(TOLD_WRITE).build();
            // The reads judge the length first, so a fragment's character it would refuse is still counted.
            for (String text : List.of(pair, seven)) {
                Constraint broken = text == pair ? Constraint.MIN_LENGTH : Constraint.MAX_LENGTH;
                long count = text == pair ? 3 : 7;
                long bound = text == pair ? 4 : 6;
                assertEquals(List.of(text, 0, text.length(), broken, count, bound),
                        List.of(assertThrows(Answered.class, () -> format.readJsonPointer(text)).told), form + " " + text);
                StringBuilder ranged = new StringBuilder("x").append(text).append('y');
                assertEquals(List.of(ranged.toString(), 1, text.length() + 1, broken, count, bound),
                        List.of(assertThrows(Answered.class,
                                () -> format.readString(ranged, 1, text.length() + 1)).told));
                byte[] octets = ("x" + text + "y").getBytes(StandardCharsets.UTF_8);
                int to = octets.length - 1;
                assertEquals(List.of(new String(octets, StandardCharsets.ISO_8859_1), 1, to, broken, count, bound),
                        List.of(assertThrows(Answered.class, () -> format.readJsonPointer(octets, 1, to)).told),
                        "of octets the count is the code points they decode to");
                assertEquals(List.of(broken, count, bound), List.of(assertThrows(Answered.class,
                        () -> format.write(new StringBuilder(), text)).told), "a String");
            }
        }
        // A pointer's text and its tokens', a pair one code point in the text form and twelve in the fragment form.
        for (Form form : Form.values()) {
            boolean fragment = form == Form.FRAGMENT;
            JsonPointer one = JsonPointer.of(face);
            JsonPointer two = JsonPointer.of(face + face);
            long ofOne = fragment ? 13 : 2;
            long ofTwo = fragment ? 25 : 3;
            JsonPointerFormat shorter = JsonPointerFormat.builder().form(form).minLength(ofTwo + 1).maxLength(64)
                    .writeRefusal(TOLD_WRITE).build();
            JsonPointerFormat longer = JsonPointerFormat.builder().form(form).maxLength(ofOne).writeRefusal(TOLD_WRITE)
                    .build();
            List<Object> tooShort = List.of(Constraint.MIN_LENGTH, ofTwo, ofTwo + 1);
            List<Object> tooLong = List.of(Constraint.MAX_LENGTH, ofTwo, ofOne);
            for (JsonPointerFormat format : List.of(shorter, longer)) {
                List<Object> told = format == shorter ? tooShort : tooLong;
                assertEquals(told, List.of(assertThrows(Answered.class,
                        () -> format.write(new StringBuilder(), two)).told), form + " pointer");
                assertEquals(told, List.of(assertThrows(Answered.class,
                        () -> format.write(new byte[64], 0, two)).told), form + " pointer into octets");
                assertEquals(told, List.of(assertThrows(Answered.class,
                        () -> format.write(new StringBuilder(), two.tokens())).told), form + " tokens");
                assertEquals(told, List.of(assertThrows(Answered.class,
                        () -> format.write(new StringBuilder(), List.of(new StringBuilder(face + face)))).told),
                        form + " tokens of a sequence not a String");
            }
        }
    }

    /** A {@code CharSequence} that counts the characters read of it. */
    private static final class Counted implements CharSequence {

        private final String text;
        long reads;

        Counted(String text) {
            this.text = text;
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            reads++;
            return text.charAt(index);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            throw new UnsupportedOperationException();
        }

        @Override
        public String toString() {
            throw new UnsupportedOperationException();
        }
    }

    /**
     * A caller's tokens are read in full to be judged, whatever the bound, since a lone surrogate is looked for in each
     * before the length is; and once, so that the pass that looks also counts what a refusal is handed.
     */
    @Test
    void aCallersTokensAreReadInFullOnceToBeJudgedWhateverTheBound() {
        Counted token = new Counted("a".repeat(1_000_000));
        assertFalse(JsonPointerFormat.STANDARD.isWritable(List.of(token)));
        assertEquals(1_000_000, token.reads, "isWritable reads each character once");
        token.reads = 0;
        JsonPointerFormat told = JsonPointerFormat.builder().writeRefusal(TOLD_WRITE).build();
        assertEquals(List.of(Constraint.MAX_LENGTH, 1_000_001L, 1_024L), List.of(assertThrows(Answered.class,
                () -> told.write(new StringBuilder(), List.of(token))).told));
        assertEquals(1_000_000, token.reads, "a refused write reads each character once, to look and to count");
        Counted lone = new Counted("a".repeat(999) + "\uDC00" + "a".repeat(1_000));
        assertFalse(JsonPointerFormat.STANDARD.isWritable(List.of(lone)));
        assertEquals(1_000, lone.reads, "the look stops at the lone surrogate");
    }

    /** Each refusal is given what the read or the write was, and its answer is what is thrown. */
    @Test
    void eachRefusalIsToldWhyAndWhereAndItsAnswerIsThrown() {
        JsonPointerFormat format = JsonPointerFormat.builder().minLength(2).maxLength(6).readRefusal(TOLD_READ)
                .writeRefusal(TOLD_WRITE).build();
        String buffer = "xy/a/~2z";
        byte[] octets = buffer.getBytes(StandardCharsets.US_ASCII);
        List<Object> syntax = List.of(buffer, 2, 7, Reason.ESCAPE, 5);
        assertEquals(syntax, List.of(assertThrows(Answered.class, () -> format.readJsonPointer(buffer, 2, 7)).told));
        assertEquals(syntax, List.of(assertThrows(Answered.class, () -> format.readJsonPointer(octets, 2, 7)).told));
        assertEquals(syntax, List.of(assertThrows(Answered.class,
                () -> format.readValue(buffer, 2, 7, JsonPointerValue.pointer())).told));
        assertEquals(syntax, List.of(assertThrows(Answered.class,
                () -> format.readValue(octets, 2, 7, JsonPointer.EMPTY, JsonPointerValue.pointer())).told));
        assertEquals(syntax, List.of(assertThrows(Answered.class, () -> format.readString(octets, 2, 7)).told));
        // A length is handed the count, the text's code points counted for the refusal, and then the bound.
        assertEquals(List.of(buffer, 2, 3, Constraint.MIN_LENGTH, 1L, 2L),
                List.of(assertThrows(Answered.class, () -> format.readJsonPointer(buffer, 2, 3)).told));
        assertEquals(List.of("/abcdefg", 0, 8, Constraint.MAX_LENGTH, 8L, 6L),
                List.of(assertThrows(Answered.class, () -> format.readJsonPointer("/abcdefg")).told));
        byte[] wide = "x/\u00e9\u00e9\u00e9\u00e9\u00e9\u00e9".getBytes(StandardCharsets.UTF_8);
        assertEquals(List.of(new String(wide, StandardCharsets.ISO_8859_1), 1, 14, Constraint.MAX_LENGTH, 7L, 6L),
                List.of(assertThrows(Answered.class, () -> format.readJsonPointer(wide, 1, 14)).told),
                "of octets the count is the code points they decode to");
        String faces = "/\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00";
        assertEquals(List.of(faces, 0, 13, Constraint.MAX_LENGTH, 7L, 6L),
                List.of(assertThrows(Answered.class, () -> format.readJsonPointer(faces)).told),
                "the count is of code points, not of UTF-16 units");
        JsonPointer farPast = JsonPointer.of("abcdefghijklmnopqrstuvwxyz");
        assertEquals(List.of(Constraint.MAX_LENGTH, 27L, 6L), List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), farPast)).told), "the whole text is counted for the refusal");
        assertEquals(List.of(Constraint.MAX_LENGTH, 27L, 6L), List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), farPast.tokens())).told));
        // A write's length is handed no value and no text, only the format, the constraint, the count and the bound.
        JsonPointer longer = JsonPointer.of("abcdef");
        List<Object> sevenPast = List.of(Constraint.MAX_LENGTH, 7L, 6L);
        assertEquals(sevenPast, List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), longer)).told));
        assertNull(longer.heldText(), "the pointer's text is not made to be counted");
        assertEquals(sevenPast, List.of(assertThrows(Answered.class, () -> format.write(new byte[8], 0, longer)).told));
        assertEquals(sevenPast, List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), longer.tokens())).told));
        assertEquals(sevenPast, List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), "/abcdef")).told), "a write of a String is handed no text either");
        assertEquals(sevenPast, List.of(assertThrows(Answered.class, () -> format.write(new StringBuilder(), faces)).told),
                "a String is counted in code points, not in UTF-16 units");
        assertEquals(List.of(Constraint.MIN_LENGTH, 0L, 2L), List.of(assertThrows(Answered.class,
                () -> format.write(new byte[8], 0, JsonPointer.EMPTY)).told));
        List<String> none = List.of();
        assertEquals(List.of(Constraint.MIN_LENGTH, 0L, 2L), List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), none)).told));
        List<StringBuilder> tokens = List.of(new StringBuilder("a/c"), new StringBuilder("def"));
        assertEquals(List.of(Constraint.MAX_LENGTH, 9L, 6L), List.of(assertThrows(Answered.class,
                () -> format.write(new StringBuilder(), tokens)).told), "the count is of the text written, /a~1c/def");
        // A write of a String refused for its syntax is handed the caller's own text, the very sequence.
        String ab = "ab";
        Answered syntaxOfAb = assertThrows(Answered.class, () -> format.write(new StringBuilder(), ab));
        assertEquals(List.of("ab", Reason.START, 0), List.of(syntaxOfAb.told));
        assertSame(ab, syntaxOfAb.sequence);
        // Every method of either refusal is handed the format that refused, so that it reads the options back.
        for (Executable refused : List.<Executable>of(() -> format.readJsonPointer(buffer, 2, 7),
                () -> format.readJsonPointer(buffer, 2, 3), () -> format.readJsonPointer("/abcdefg"),
                () -> format.readValue(octets, 2, 7, JsonPointerValue.pointer()),
                () -> format.write(new StringBuilder(), longer), () -> format.write(new byte[8], 0, longer),
                () -> format.write(new StringBuilder(), none), () -> format.write(new StringBuilder(), "ab"),
                () -> format.write(new StringBuilder(), "/abcdefg"))) {
            Answered answered = assertThrows(Answered.class, refused);
            assertSame(format, answered.format);
            assertEquals(6L, answered.format.maxLength());
        }
    }

    /**
     * A read's refusal is handed the very sequence the read was given, the same reference, with the range, so that a
     * caller may know its call by it; a read of octets hands a view of the caller's array made for the call, each
     * character the octet of its value.
     */
    @Test
    void aReadsRefusalIsHandedTheVerySequenceTheReadWasGiven() {
        JsonPointerFormat format = JsonPointerFormat.builder().maxLength(6).readRefusal(TOLD_READ).build();
        StringBuilder builder = new StringBuilder("xy/a/~2z");
        String text = "xy/abcdefgh";
        for (CharSequence given : List.<CharSequence>of(builder, text, "/a/~2")) {
            int to = given.length();
            int from = given.charAt(0) == '/' ? 0 : 2;
            for (Executable read : List.<Executable>of(() -> format.readJsonPointer(given, from, to),
                    () -> format.readString(given, from, to), () -> format.readValue(given, from, to,
                            JsonPointerValue.pointer()), () -> format.readValue(given, from, to, JsonPointer.EMPTY,
                            JsonPointerValue.pointer()))) {
                Answered answered = assertThrows(Answered.class, read);
                assertSame(given, answered.sequence);
                assertEquals(List.of(from, to), List.of(answered.told[1], answered.told[2]));
            }
        }
        assertSame(text, assertThrows(Answered.class, () -> format.readJsonPointer(text)).sequence);
        byte[] octets = "xy/a/~2z".getBytes(StandardCharsets.US_ASCII);
        Answered first = assertThrows(Answered.class, () -> format.readJsonPointer(octets, 2, 7));
        Answered second = assertThrows(Answered.class, () -> format.readJsonPointer(octets, 2, 7));
        assertEquals(octets.length, first.sequence.length());
        for (int i = 0; i < octets.length; i++) {
            assertEquals(octets[i] & 0xFF, first.sequence.charAt(i));
        }
        assertNotSame(first.sequence, second.sequence, "a view is made for each refusal");
    }

    /** {@code isWritable} of a text answers what the write of it does, which is what {@code isValid} answers. */
    @Test
    void aTextIsWritableExactlyWhereItsWriteSucceeds() {
        for (JsonPointerFormat format : FORMATS) {
            for (String text : List.of("", "/a", "/a/~2", "a", "/%61", "/c%20d", "/abcdefghijklm", "/é", "/\uD800")) {
                boolean writable = format.isWritable(text);
                assertEquals(format.isValid(text), writable, text);
                assertEquals(writable, format.isWritable(new StringBuilder(text)), text);
                StringBuilder sink = new StringBuilder();
                if (writable) {
                    format.write(sink, text);
                    assertEquals(text, sink.toString());
                } else {
                    assertThrows(JsonPointerParserException.class, () -> format.write(sink, text), text);
                    assertEquals("", sink.toString());
                }
            }
        }
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> JsonPointerFormat.STANDARD.isWritable((CharSequence) null)).getMessage());
    }

    /** No try read and no check calls the refusal, which here would fail the test. */
    @Test
    void neitherATryReadNorTheCheckCallsTheRefusal() {
        ReadRefusal never = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                throw new AssertionError("syntax is called");
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                throw new AssertionError("length is called");
            }
        };
        JsonPointerFormat format = JsonPointerFormat.builder().maxLength(8).readRefusal(never).build();
        byte[] octets = "x/a/~2/b".getBytes(StandardCharsets.US_ASCII);
        for (String text : List.of("/a/~2", "/abcdefgh", "a", "/\uD800")) {
            assertFalse(format.isValid(text));
            assertEquals(Optional.empty(), format.tryReadJsonPointer(text));
            assertEquals(Optional.empty(), format.tryReadString(text));
            assertEquals(Optional.empty(), format.tryReadValue(text, JsonPointerValue.pointer()));
            assertEquals(Optional.empty(), format.tryReadValue(text, JsonPointer.EMPTY, JsonPointerValue.pointer()));
        }
        assertFalse(format.isValid(octets, 1, 6));
        assertEquals(Optional.empty(), format.tryReadJsonPointer(octets, 1, 6));
        assertEquals(Optional.of(JsonPointer.of("a")), format.tryReadJsonPointer(octets, 1, 3));
        assertEquals(Optional.of(JsonPointer.of("a")), format.tryReadValue(octets, 1, 3, JsonPointerValue.pointer()));
        assertTrue(format.isValid("x/a", 1, 3));
    }

    /** The value function is given at the read: called once, after the whole text is judged, never for one refused. */
    @Test
    void theValueFunctionIsGivenAtTheReadAndCalledOnlyForATextAdmitted() {
        int[] calls = new int[2];
        JsonPointerValue<String> join = new JsonPointerValue<>() {

            @Override
            public String start() {
                calls[0]++;
                return ">";
            }

            @Override
            public String token(String value, CharSequence token, int from, int to) {
                calls[1]++;
                return value + "[" + token.subSequence(from, to) + "]";
            }
        };
        JsonPointerFormat format = JsonPointerFormat.STANDARD;
        assertEquals(">[a][b/c][]", format.readValue("/a/b~1c/", join));
        assertEquals(List.of(1, 3), List.of(calls[0], calls[1]));
        assertEquals("<[a]", format.readValue("/a", "<", join));
        assertEquals("<", format.readValue("", "<", join));
        assertEquals("the value function answered null", assertThrows(NullPointerException.class,
                () -> format.readValue("", null, join)).getMessage(), "the empty text answers its start, never null");
        assertEquals(">", format.readValue("", join));
        assertEquals(">[é]", format.readValue("/é".getBytes(StandardCharsets.UTF_8), 0, 3, join));
        assertEquals("<[é]", format.readValue("x/éy".getBytes(StandardCharsets.UTF_8), 1, 4, "<", join));
        assertEquals(">[c d]", JsonPointerFormat.FRAGMENT.readValue("/c%20d", join));
        assertEquals(Optional.of("<[a]"), format.tryReadValue("x/a", 1, 3, "<", join));
        assertEquals(List.of(4, 8), List.of(calls[0], calls[1]));
        assertThrows(JsonPointerSyntaxException.class, () -> format.readValue("/a/~2", join));
        assertThrows(JsonPointerSyntaxException.class, () -> format.readValue("/a/~2", "<", join));
        assertEquals(Optional.empty(), format.tryReadValue("/a/~2", join));
        assertEquals(List.of(4, 8), List.of(calls[0], calls[1]), "a refused text calls neither function");
        // A fold whose last value is null is the value function's fault, thrown by a read and a try read alike, so that
        // nothing answers null and an empty try read is a refusal alone. A null on the way is passed on.
        JsonPointerValue<Object> toNull = JsonPointerValue.of(() -> "start", (value, token, from, to) -> null);
        for (Executable read : List.<Executable>of(() -> format.readValue("/a", toNull),
                () -> format.tryReadValue("/a", toNull), () -> format.readValue("x/a", 1, 3, toNull),
                () -> format.tryReadValue("/a".getBytes(StandardCharsets.US_ASCII), 0, 2, "s", toNull),
                () -> format.readValue("/a", "s", toNull), () -> JsonPointerFormat.FRAGMENT.readValue("/a", toNull))) {
            assertEquals("the value function answered null",
                    assertThrows(NullPointerException.class, read).getMessage());
        }
        assertEquals(Optional.of("start"), format.tryReadValue("", toNull));
        JsonPointerValue<Object> throughNull = JsonPointerValue.of(() -> "start",
                (value, token, from, to) -> value == null ? "after" : null);
        assertEquals("after", format.readValue("/a/b", throughNull));
    }

    /** The pointer value is built directly, and answers what a fold through its own methods answers, from each start. */
    @Test
    void thePointerValueAgreesWithAFoldThroughItsOwnMethods() {
        JsonPointerValue<JsonPointer> p = JsonPointerValue.pointer();
        JsonPointerValue<JsonPointer> folded = JsonPointerValue.of(p::start, p::token);
        List<JsonPointer> starts = new ArrayList<>(List.of(JsonPointer.EMPTY, JsonPointer.of("x", "y")));
        starts.add(null);
        for (JsonPointerFormat format : List.of(JsonPointerFormat.STANDARD, JsonPointerFormat.FRAGMENT)) {
            for (String text : List.of("", "/a", "/a~1b/~0", "/c%20d", "/%C3%A9/$")) {
                if (!format.isValid(text)) {
                    continue;
                }
                byte[] octets = text.getBytes(StandardCharsets.UTF_8);
                assertEquals(format.readValue(text, folded), format.readValue(text, p), text);
                assertEquals(format.readValue(text, folded), format.readJsonPointer(text), text);
                assertEquals(format.readValue(octets, 0, octets.length, folded),
                        format.readJsonPointer(octets, 0, octets.length), text);
                for (JsonPointer start : starts) {
                    assertEquals(outcome(() -> format.readValue(text, start, folded)),
                            outcome(() -> format.readValue(text, start, p)), text);
                    assertEquals(outcome(() -> format.readValue(octets, 0, octets.length, start, folded)),
                            outcome(() -> format.readValue(octets, 0, octets.length, start, p)), text);
                }
            }
        }
        JsonPointer base = JsonPointer.of("a", "b");
        assertEquals("/a/b/c~1d/", JsonPointerFormat.STANDARD.readValue("/c~1d/", base, p).text());
        assertSame(base, JsonPointerFormat.STANDARD.readValue("", base, p));
    }

    /** What a read answers, or the {@code NullPointerException} it throws where a fold's last value is null. */
    private static Object outcome(Supplier<Object> read) {
        try {
            return read.get();
        } catch (NullPointerException e) {
            return e.getMessage();
        }
    }

    /** The tokens written by parts are a caller's to give, and are checked as {@code JsonPointer.of} checks them. */
    @Test
    void aWriteByTokensTakesWhatAReadHandsAValueFunctionAndNoMore() {
        StringBuilder sink = new StringBuilder();
        JsonPointerFormat.STANDARD.write(sink, List.of(new StringBuilder("a/b"), "~", ""));
        assertEquals("/a~1b/~0/", sink.toString());
        // A token the form cannot spell is the write refusal's unwritable, handed the reason and nothing of the value.
        for (JsonPointerFormat format : List.of(JsonPointerFormat.STANDARD, JsonPointerFormat.FRAGMENT)) {
            for (List<String> lone : List.of(List.of("a", "x\uD800"), List.of("\uDC00"), List.of("\uDE00\uD83D"))) {
                assertEquals(JsonPointerTextException.Reason.LONE_SURROGATE,
                        assertThrows(JsonPointerTextException.class, () -> format.write(sink, lone)).reason());
                assertFalse(format.isWritable(lone), "a value the form cannot spell is not writable");
            }
        }
        JsonPointerFormat told = JsonPointerFormat.builder().maxLength(1).writeRefusal(TOLD_WRITE).build();
        Answered unwritable = assertThrows(Answered.class, () -> told.write(sink, List.of("abcdef\uD800")));
        assertEquals(List.of(JsonPointerTextException.Reason.LONE_SURROGATE), List.of(unwritable.told),
                "judged before the length, which the value does not have");
        assertSame(told, unwritable.format);
        List<String> withNull = new ArrayList<>();
        withNull.add(null);
        assertEquals("token", assertThrows(NullPointerException.class,
                () -> JsonPointerFormat.STANDARD.write(sink, withNull)).getMessage());
        assertEquals("/a~1b/~0/", sink.toString());
    }

    @Test
    void theBuilderHasTheFormsBoundsAndRefusesWhatNoFormatHas() {
        // An accessor answers what holds in the format, the default where nothing was given, and the default is held.
        assertEquals(List.of(Form.TEXT, 0L, 1_024L), List.of(JsonPointerFormat.STANDARD.form(),
                JsonPointerFormat.STANDARD.minLength(), JsonPointerFormat.STANDARD.maxLength()));
        assertEquals(List.of(Form.FRAGMENT, 0L, 8_192L), List.of(JsonPointerFormat.FRAGMENT.form(),
                JsonPointerFormat.FRAGMENT.minLength(), JsonPointerFormat.FRAGMENT.maxLength()));
        assertEquals(List.of(Form.TEXT, 0L, 1_024L), List.of(JsonPointerFormat.builder().build().form(),
                JsonPointerFormat.builder().build().minLength(), JsonPointerFormat.builder().build().maxLength()));
        assertEquals(8_192L, JsonPointerFormat.builder().form(Form.FRAGMENT).build().maxLength(),
                "the default follows the form");
        assertTrue(JsonPointerFormat.STANDARD.isValid("/".repeat(1_024)));
        assertFalse(JsonPointerFormat.STANDARD.isValid("/".repeat(1_025)));
        assertTrue(JsonPointerFormat.FRAGMENT.isValid("/".repeat(8_192)));
        assertFalse(JsonPointerFormat.FRAGMENT.isValid("/".repeat(8_193)));
        JsonPointerFormat.Builder builder = JsonPointerFormat.builder().maxLength(10).maxLength(20).minLength(3);
        assertEquals(List.of(3L, 20L), List.of(builder.build().minLength(), builder.build().maxLength()));
        assertEquals(8_192L, JsonPointerFormat.builder().maxLength(8_192).build().maxLength());
        assertEquals(65_536L, JsonPointerFormat.builder().maxLength(65_536).form(Form.FRAGMENT).build().maxLength());
        assertEquals("maxLength, " + Long.MAX_VALUE + ", is greater than 8192, the most it may be", assertThrows(
                IllegalArgumentException.class, () -> JsonPointerFormat.builder().maxLength(Long.MAX_VALUE).build())
                .getMessage(), "a figure past an int is refused, never cut to one");
        assertEquals("minLength, 4294967296, is greater than maxLength, 1024", assertThrows(
                IllegalArgumentException.class, () -> JsonPointerFormat.builder().minLength(1L << 32).build())
                .getMessage());
        assertEquals("maxLength, 8193, is greater than 8192, the most it may be", assertThrows(
                IllegalArgumentException.class, () -> JsonPointerFormat.builder().maxLength(8_193).build())
                .getMessage());
        assertEquals("maxLength, 65537, is greater than 65536, the most it may be", assertThrows(
                IllegalArgumentException.class, () -> JsonPointerFormat.builder().form(Form.FRAGMENT)
                        .maxLength(65_537).build()).getMessage());
        assertEquals("minLength, 1025, is greater than maxLength, 1024", assertThrows(IllegalArgumentException.class,
                () -> JsonPointerFormat.builder().minLength(1_025).build()).getMessage());
        assertEquals("minLength is negative: -1", assertThrows(IllegalArgumentException.class,
                () -> JsonPointerFormat.builder().minLength(-1).build()).getMessage());
        assertEquals("maxLength is negative: -1", assertThrows(IllegalArgumentException.class,
                () -> JsonPointerFormat.builder().maxLength(-1).build()).getMessage());
        assertEquals("form", assertThrows(NullPointerException.class, () -> JsonPointerFormat.builder().form(null))
                .getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> JsonPointerFormat.builder().readRefusal(null)).getMessage());
        assertEquals("refusal", assertThrows(NullPointerException.class,
                () -> JsonPointerFormat.builder().writeRefusal(null)).getMessage());
    }

    @Test
    void everyMethodRefusesANullItDoesNotTake() {
        JsonPointerFormat format = JsonPointerFormat.STANDARD;
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> format.readJsonPointer((CharSequence) null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> format.readString((byte[]) null, 0, 0)).getMessage());
        assertEquals("value", assertThrows(NullPointerException.class, () -> format.readValue("/a", null))
                .getMessage());
        assertEquals("value", assertThrows(NullPointerException.class, () -> format.tryReadValue("/~", null))
                .getMessage());
        assertEquals("sink", assertThrows(NullPointerException.class, () -> format.write(null, JsonPointer.EMPTY))
                .getMessage());
        assertEquals("pointer", assertThrows(NullPointerException.class,
                () -> format.write(new StringBuilder(), (JsonPointer) null)).getMessage());
        assertEquals("text", assertThrows(NullPointerException.class,
                () -> format.write(new StringBuilder(), (String) null)).getMessage());
        assertEquals("tokens", assertThrows(NullPointerException.class,
                () -> format.write(new StringBuilder(), (List<String>) null)).getMessage());
        assertEquals("destination", assertThrows(NullPointerException.class,
                () -> format.write(null, 0, JsonPointer.EMPTY)).getMessage());
        assertEquals("pointer", assertThrows(NullPointerException.class, () -> format.isWritable((JsonPointer) null))
                .getMessage());
        assertEquals("tokens", assertThrows(NullPointerException.class,
                () -> format.isWritable((List<String>) null)).getMessage());
        assertThrows(IndexOutOfBoundsException.class, () -> format.readJsonPointer("/a", 1, 3));
        assertThrows(IndexOutOfBoundsException.class, () -> format.isValid(new byte[2], -1, 1));
    }

    /** A refusal that answers null breaks its contract, and the read throws what {@code throw null} throws. */
    @Test
    void aRefusalThatAnswersNullIsThrownAsANullPointerException() {
        ReadRefusal answersNull = new ReadRefusal() {

            @Override
            public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format,
                    Reason reason, int index) {
                return null;
            }

            @Override
            public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                    Constraint constraint, long count, long bound) {
                return null;
            }
        };
        JsonPointerFormat format = JsonPointerFormat.builder().readRefusal(answersNull).build();
        assertThrows(NullPointerException.class, () -> format.readJsonPointer("a"));
    }

    /** A byte destination too short is refused before anything is written, after the options are judged. */
    @Test
    void aByteWriteRefusesADestinationTooShortBeforeWritingAnything() {
        JsonPointer pointer = JsonPointer.of("é", "a b");
        byte[] text = new byte[pointer.textOctets()];
        byte[] fragment = new byte[pointer.fragmentOctets()];
        assertEquals(text.length, JsonPointerFormat.STANDARD.write(text, 0, pointer));
        assertEquals("/é/a b", new String(text, StandardCharsets.UTF_8));
        assertEquals(fragment.length, JsonPointerFormat.FRAGMENT.write(fragment, 0, pointer));
        assertEquals("/%C3%A9/a%20b", new String(fragment, StandardCharsets.US_ASCII));
        byte[] short1 = new byte[text.length - 1];
        assertThrows(IndexOutOfBoundsException.class, () -> JsonPointerFormat.STANDARD.write(short1, 0, pointer));
        assertArrayEquals(new byte[short1.length], short1);
        assertThrows(IndexOutOfBoundsException.class, () -> JsonPointerFormat.FRAGMENT.write(fragment, 1, pointer));
        assertThrows(IndexOutOfBoundsException.class, () -> JsonPointerFormat.STANDARD.write(text, -1, pointer));
    }
}
