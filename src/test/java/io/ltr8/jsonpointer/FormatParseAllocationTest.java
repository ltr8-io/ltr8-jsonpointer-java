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

import static io.ltr8.jsonpointer.AllocationProbe.sink;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerFormat.ReadRefusal;
import io.ltr8.jsonpointer.JsonPointerFormat.WriteRefusal;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a read and a write of a {@link JsonPointerFormat} allocate: a read on success beyond the {@link JsonPointer} it
 * returns, its array and its tokens, and on a refusal by the throwing form and by the forms that do not throw; a write
 * into a destination of room enough. The README's tables state these figures, and this test holds each as a ceiling.
 *
 * <p>The value is built directly by the constructor, with the same text held, over the same tokens each made as the
 * read makes it, a range of a text copied or octets decoded, so what is left is what the read allocates and drops.
 * The JDK's decoder allocates more on some versions than on others, and the value made through it counts it.
 */
class FormatParseAllocationTest {

    private static final String TEXT = "/foo/0";
    private static final String IN_BUFFER = "ref=/foo/0;";
    private static final int FROM = 4;
    private static final int TO = 10;
    private static final StringBuilder BUILDER = new StringBuilder(TEXT);
    private static final byte[] OCTETS = IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final String ESCAPED = "/a~1b/0";
    private static final String REFUSED = "/foo/~2";
    private static final String REFUSED_IN_BUFFER = "ref=/foo/~2;";
    private static final byte[] REFUSED_OCTETS = REFUSED_IN_BUFFER.getBytes(StandardCharsets.US_ASCII);
    private static final int REFUSED_TO = 11;
    private static final String LONG = "/".repeat(1_025);
    private static final byte[] LONG_OCTETS = LONG.getBytes(StandardCharsets.US_ASCII);
    private static final String ENCODED = "/c%25d/0";
    private static final String FRAGMENT_REFUSED = "/foo/%2";
    private static final String BEYOND_ASCII = "/f\u00E9\u00E9/0\uD83D\uDE00";
    private static final String LONE = "/f\u00E9\u00E9/0\uD83D";
    private static final StringBuilder LONG_BUILDER = new StringBuilder(LONG);
    private static final byte[] BEYOND_ASCII_OCTETS = BEYOND_ASCII.getBytes(StandardCharsets.UTF_8);
    private static final byte[] NO_UTF8_EARLY = "/a\u00E9".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] NO_UTF8_LATE = ("/" + "a".repeat(200) + "\u00E9").getBytes(StandardCharsets.ISO_8859_1);

    private static final Supplier<String> FOO = copied("foo");
    private static final Supplier<String> ZERO = copied("0");
    private static final Supplier<String> A_B = copied("a/b");
    private static final Supplier<String> FOO_OCTETS = decoded("foo", StandardCharsets.ISO_8859_1);
    private static final Supplier<String> ZERO_OCTETS = decoded("0", StandardCharsets.ISO_8859_1);
    private static final Supplier<String> C_D_DECODED = decoded("c%d", StandardCharsets.UTF_8);

    private static final JsonPointerFormat TEXT_FORMAT = JsonPointerFormat.STANDARD;
    private static final JsonPointerFormat FRAGMENT = JsonPointerFormat.FRAGMENT;

    /** A value function that captures nothing and returns the value it is given. */
    private static final Object HELD = new Object();
    private static final JsonPointerValue<Object> SAME = JsonPointerValue.of(() -> HELD, (value, token, from, to) -> value);

    /** Refusals that answer an exception they hold, of no stack trace, so that a refusal allocates nothing. */
    private static final RuntimeException ANSWER = new RuntimeException(null, null, false, false) { };
    private static final ReadRefusal HELD_READ = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint, long count, long bound) {
            return ANSWER;
        }
    };
    private static final JsonPointerFormat HELD_FRAGMENT = JsonPointerFormat.builder()
            .form(JsonPointerFormat.Form.FRAGMENT).readRefusal(HELD_READ).build();
    private static final WriteRefusal HELD_WRITE = new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException unwritable(JsonPointerFormat format, JsonPointerTextException.Reason reason) {
            return ANSWER;
        }

        @Override
        public RuntimeException length(JsonPointerFormat format, Constraint constraint, long count, long bound) {
            return ANSWER;
        }
    };
    private static final JsonPointerFormat HELD_REFUSALS = JsonPointerFormat.builder().readRefusal(HELD_READ)
            .writeRefusal(HELD_WRITE).maxLength(20).build();

    private static final JsonPointer POINTER = JsonPointerFormat.STANDARD.readJsonPointer(TEXT);
    private static final JsonPointer UNHELD = JsonPointer.of("foo", "a/b", "é");
    private static final JsonPointer TOO_LONG = JsonPointer.of("0123456789", "0123456789");
    private static final List<String> TOO_LONG_TOKENS = List.of("0123456789", "0123456789");
    private static final List<String> LONE_TOKENS = List.of("01234", "5\uD800");
    private static final String TOO_LONG_TEXT = "/0123456789/0123456789";
    private static final List<String> TOKENS = List.of("foo", "a/b", "é");
    private static final byte[] WRITTEN = new byte[64];
    private static final StringBuilder WRITTEN_BUILDER = new StringBuilder(64);

    @BeforeAll
    static void measurable() {
        assumeTrue(AllocationProbe.supported(), "needs HotSpot's per-thread allocation counter");
    }

    private static Supplier<String> copied(String token) {
        String text = "/" + token;
        return () -> text.substring(1);
    }

    private static Supplier<String> decoded(String token, Charset charset) {
        byte[] octets = token.getBytes(charset);
        return () -> new String(octets, 0, octets.length, charset);
    }

    private static Runnable value(Supplier<String> first, Supplier<String> second, String text) {
        return () -> sink = new JsonPointer(new String[] {first.get(), second.get()}, text);
    }

    private static void caught(Runnable call) {
        try {
            call.run();
        } catch (RuntimeException e) {
            sink = e;
        }
    }

    @Test
    void text() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, the text");
        Runnable held = value(FOO, ZERO, TEXT);
        Runnable unheld = value(FOO, ZERO, null);
        ledger.noneBeyond("readJsonPointer \"" + TEXT + "\"", () -> sink = TEXT_FORMAT.readJsonPointer(TEXT), held);
        ledger.noneBeyond("readJsonPointer ranged", () -> sink = TEXT_FORMAT.readJsonPointer(IN_BUFFER, FROM, TO),
                unheld);
        ledger.noneBeyond("readJsonPointer StringBuilder", () -> sink = TEXT_FORMAT.readJsonPointer(BUILDER), unheld);
        ledger.beyondAtMost("tryReadJsonPointer", () -> sink = TEXT_FORMAT.tryReadJsonPointer(TEXT), held, 16);
        ledger.beyondAtMost("tryReadJsonPointer ranged", () -> sink = TEXT_FORMAT.tryReadJsonPointer(IN_BUFFER, FROM,
                TO), unheld, 16);
        ledger.none("isValid", () -> sink = TEXT_FORMAT.isValid(TEXT));
        ledger.none("isValid ranged", () -> sink = TEXT_FORMAT.isValid(IN_BUFFER, FROM, TO));
        ledger.none("isValid beyond ASCII", () -> sink = TEXT_FORMAT.isValid(BEYOND_ASCII));
        ledger.none("isValid refused, a lone surrogate", () -> sink = TEXT_FORMAT.isValid(LONE));
        ledger.beyondAtMost("readJsonPointer \"" + ESCAPED + "\"", () -> sink = TEXT_FORMAT.readJsonPointer(ESCAPED),
                value(A_B, ZERO, ESCAPED), 48);
        ledger.throwsAtMost("readJsonPointer refused \"" + REFUSED + "\"", JsonPointerSyntaxException.class,
                () -> sink = TEXT_FORMAT.readJsonPointer(REFUSED), 2880);
        ledger.none("tryReadJsonPointer refused", () -> sink = TEXT_FORMAT.tryReadJsonPointer(REFUSED));
        ledger.none("isValid refused", () -> sink = TEXT_FORMAT.isValid(REFUSED));
        ledger.none("the empty pointer", () -> sink = TEXT_FORMAT.readJsonPointer(""));
        ledger.throwsAtMost("readJsonPointer refused for its length", JsonPointerConstraintException.class,
                () -> sink = TEXT_FORMAT.readJsonPointer(LONG), 2896);
        ledger.none("isValid refused for its length", () -> sink = TEXT_FORMAT.isValid(LONG));
        ledger.none("tryReadJsonPointer refused for its length",
                () -> sink = TEXT_FORMAT.tryReadJsonPointer(LONG_BUILDER));
        ledger.none("readString of a whole String", () -> sink = TEXT_FORMAT.readString(TEXT));
        ledger.none("tryReadString refused", () -> sink = TEXT_FORMAT.tryReadString(REFUSED));
    }

    @Test
    void octets() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, the text in octets");
        Runnable unheld = value(FOO_OCTETS, ZERO_OCTETS, null);
        ledger.noneBeyond("readJsonPointer byte[]", () -> sink = TEXT_FORMAT.readJsonPointer(OCTETS, FROM, TO),
                unheld);
        ledger.beyondAtMost("tryReadJsonPointer byte[]", () -> sink = TEXT_FORMAT.tryReadJsonPointer(OCTETS, FROM, TO),
                unheld, 16);
        ledger.none("isValid byte[]", () -> sink = TEXT_FORMAT.isValid(OCTETS, FROM, TO));
        ledger.none("isValid byte[] beyond ASCII",
                () -> sink = TEXT_FORMAT.isValid(BEYOND_ASCII_OCTETS, 0, BEYOND_ASCII_OCTETS.length));
        ledger.none("isValid byte[] refused, no UTF-8 at index 2",
                () -> sink = TEXT_FORMAT.isValid(NO_UTF8_EARLY, 0, NO_UTF8_EARLY.length));
        ledger.atMost("isValid byte[] refused, no UTF-8 at index 201",
                () -> sink = TEXT_FORMAT.isValid(NO_UTF8_LATE, 0, NO_UTF8_LATE.length), 16);
        ledger.none("isValid byte[] refused", () -> sink = TEXT_FORMAT.isValid(REFUSED_OCTETS, FROM, REFUSED_TO));
        ledger.throwsAtMost("readJsonPointer byte[] refused", JsonPointerSyntaxException.class,
                () -> sink = TEXT_FORMAT.readJsonPointer(REFUSED_OCTETS, FROM, REFUSED_TO), 2896);
        ledger.none("tryReadJsonPointer byte[] refused",
                () -> sink = TEXT_FORMAT.tryReadJsonPointer(REFUSED_OCTETS, FROM, REFUSED_TO));
        ledger.none("isValid byte[] refused for its length",
                () -> sink = TEXT_FORMAT.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
    }

    @Test
    void fragment() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, the fragment");
        Runnable unheld = value(FOO, ZERO, null);
        ledger.noneBeyond("readJsonPointer \"" + TEXT + "\"", () -> sink = FRAGMENT.readJsonPointer(TEXT), unheld);
        ledger.noneBeyond("readJsonPointer byte[]", () -> sink = FRAGMENT.readJsonPointer(OCTETS, FROM, TO),
                value(FOO_OCTETS, ZERO_OCTETS, null));
        ledger.none("isValid", () -> sink = FRAGMENT.isValid(TEXT));
        ledger.none("isValid byte[]", () -> sink = FRAGMENT.isValid(OCTETS, FROM, TO));
        ledger.beyondAtMost("tryReadJsonPointer", () -> sink = FRAGMENT.tryReadJsonPointer(TEXT), unheld, 16);
        ledger.beyondAtMost("readJsonPointer \"" + ENCODED + "\"", () -> sink = FRAGMENT.readJsonPointer(ENCODED),
                value(C_D_DECODED, ZERO, null), 24);
        ledger.throwsAtMost("readJsonPointer refused \"" + FRAGMENT_REFUSED + "\"", JsonPointerSyntaxException.class,
                () -> sink = FRAGMENT.readJsonPointer(FRAGMENT_REFUSED), 2896);
        ledger.none("tryReadJsonPointer refused", () -> sink = FRAGMENT.tryReadJsonPointer(FRAGMENT_REFUSED));
        ledger.none("isValid refused", () -> sink = FRAGMENT.isValid(FRAGMENT_REFUSED));
    }

    /**
     * A value function that captures nothing and returns what it holds, given at the read: a read of tokens handed in
     * place allocates nothing over a {@link CharSequence}, from the fold's start or from one given, and over octets the
     * one view it hands them in. A refusal that answers an exception it holds allocates nothing.
     */
    @Test
    void callerFunctions() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, the caller's functions");
        ledger.none("readValue", () -> sink = TEXT_FORMAT.readValue(TEXT, SAME));
        ledger.none("readValue ranged", () -> sink = TEXT_FORMAT.readValue(IN_BUFFER, FROM, TO, SAME));
        ledger.none("readValue StringBuilder", () -> sink = TEXT_FORMAT.readValue(BUILDER, SAME));
        ledger.none("readValue from a start", () -> sink = TEXT_FORMAT.readValue(TEXT, HELD, SAME));
        ledger.none("readValue ranged from a start", () -> sink = TEXT_FORMAT.readValue(IN_BUFFER, FROM, TO, HELD,
                SAME));
        ledger.none("a fragment's readValue", () -> sink = FRAGMENT.readValue(TEXT, SAME));
        ledger.none("a fragment's readValue from a start", () -> sink = FRAGMENT.readValue(TEXT, HELD, SAME));
        ledger.atMost("readValue byte[]", () -> sink = TEXT_FORMAT.readValue(OCTETS, FROM, TO, SAME), 16);
        ledger.atMost("readValue byte[] from a start", () -> sink = TEXT_FORMAT.readValue(OCTETS, FROM, TO, HELD,
                SAME), 16);
        ledger.atMost("tryReadValue", () -> sink = TEXT_FORMAT.tryReadValue(TEXT, SAME), 16);
        ledger.atMost("tryReadValue ranged", () -> sink = TEXT_FORMAT.tryReadValue(IN_BUFFER, FROM, TO, SAME), 16);
        ledger.atMost("tryReadValue StringBuilder", () -> sink = TEXT_FORMAT.tryReadValue(BUILDER, SAME), 16);
        ledger.atMost("a fragment's tryReadValue", () -> sink = FRAGMENT.tryReadValue(TEXT, SAME), 16);
        ledger.none("a fragment's readValue ranged", () -> sink = FRAGMENT.readValue(IN_BUFFER, FROM, TO, SAME));
        ledger.none("a fragment's readValue StringBuilder", () -> sink = FRAGMENT.readValue(BUILDER, SAME));
        ledger.none("readValue StringBuilder from a start", () -> sink = TEXT_FORMAT.readValue(BUILDER, HELD, SAME));
        ledger.atMost("a fragment's readValue byte[]", () -> sink = FRAGMENT.readValue(OCTETS, FROM, TO, SAME), 16);
        ledger.atMost("a fragment's readValue byte[] from a start",
                () -> sink = FRAGMENT.readValue(OCTETS, FROM, TO, HELD, SAME), 16);
        ledger.none("isValid calls no function", () -> sink = HELD_REFUSALS.isValid(TEXT));
        ledger.none("tryReadValue refused", () -> sink = TEXT_FORMAT.tryReadValue(REFUSED, SAME));
        ledger.none("tryReadValue refused for its length", () -> sink = TEXT_FORMAT.tryReadValue(LONG, SAME));
        ledger.none("readValue refused, a held exception", () -> caught(() -> HELD_REFUSALS.readValue(REFUSED, SAME)));
        ledger.none("readValue refused from a start, a held exception",
                () -> caught(() -> HELD_REFUSALS.readValue(REFUSED, HELD, SAME)));
        ledger.none("a fragment's readValue refused, a held exception",
                () -> caught(() -> HELD_FRAGMENT.readValue(REFUSED, SAME)));
        ledger.atMost("readValue byte[] refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.readValue(LONG_OCTETS, 0, LONG_OCTETS.length, SAME)), 16);
        ledger.atMost("readValue byte[] refused from a start, a held exception",
                () -> caught(() -> HELD_REFUSALS.readValue(REFUSED_OCTETS, FROM, REFUSED_TO, HELD, SAME)), 16);
        ledger.none("readString refused, a held exception", () -> caught(() -> HELD_REFUSALS.readString(REFUSED)));
        ledger.throwsAtMost("readValue refused, ReadRefusal.throwing()", JsonPointerSyntaxException.class,
                () -> sink = TEXT_FORMAT.readValue(REFUSED, SAME), 2880);
        ledger.none("readJsonPointer refused, a held exception", () -> caught(() -> HELD_REFUSALS.readJsonPointer(
                REFUSED)));
        ledger.none("readJsonPointer refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.readJsonPointer(LONG)));
        ledger.atMost("readJsonPointer byte[] refused, a held exception",
                () -> caught(() -> HELD_REFUSALS.readJsonPointer(REFUSED_OCTETS, FROM, REFUSED_TO)), 16);
    }

    /**
     * What is written into a destination of room enough allocates nothing, a refused write nothing either, and nothing
     * read off the value does.
     */
    @Test
    void writesAndTheValue() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, written");
        ledger.none("write byte[] text", () -> sink = TEXT_FORMAT.write(WRITTEN, 1, UNHELD));
        ledger.none("write byte[] fragment", () -> sink = FRAGMENT.write(WRITTEN, 1, UNHELD));
        ledger.none("write StringBuilder text with room", () -> {
            WRITTEN_BUILDER.setLength(0);
            TEXT_FORMAT.write(WRITTEN_BUILDER, UNHELD);
        });
        ledger.none("write StringBuilder held text", () -> {
            WRITTEN_BUILDER.setLength(0);
            TEXT_FORMAT.write(WRITTEN_BUILDER, POINTER);
        });
        ledger.none("write StringBuilder fragment with room", () -> {
            WRITTEN_BUILDER.setLength(0);
            FRAGMENT.write(WRITTEN_BUILDER, UNHELD);
        });
        ledger.none("write StringBuilder String", () -> {
            WRITTEN_BUILDER.setLength(0);
            TEXT_FORMAT.write(WRITTEN_BUILDER, TEXT);
        });
        ledger.atMost("write StringBuilder tokens, their array copied", () -> {
            WRITTEN_BUILDER.setLength(0);
            TEXT_FORMAT.write(WRITTEN_BUILDER, TOKENS);
        }, 48);
        ledger.none("isWritable", () -> sink = TEXT_FORMAT.isWritable(UNHELD));
        ledger.none("isWritable of a text", () -> sink = TEXT_FORMAT.isWritable(TEXT));
        ledger.none("isWritable of a text refused", () -> sink = HELD_REFUSALS.isWritable(TOO_LONG_TEXT));
        ledger.none("isWritable refused", () -> sink = HELD_REFUSALS.isWritable(TOO_LONG));
        ledger.atMost("isWritable tokens, their array copied", () -> sink = TEXT_FORMAT.isWritable(TOKENS), 48);
        ledger.none("textOctets", () -> sink = UNHELD.textOctets());
        ledger.none("fragmentOctets", () -> sink = UNHELD.fragmentOctets());
        ledger.none("text() held", () -> sink = POINTER.text());
        ledger.none("size, token", () -> sink = POINTER.token(POINTER.size() - 1));
        ledger.none("arrayIndex", () -> sink = JsonPointer.arrayIndex(TEXT, 5, 6) + 0);
        ledger.none("a write refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, TOO_LONG)));
        ledger.none("a byte write refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN, 0, TOO_LONG)));
        ledger.none("a write of a String refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, TOO_LONG_TEXT)));
        ledger.none("a write of a String refused for its syntax, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, REFUSED)));
        ledger.atMost("a write by tokens refused for its length, their array copied, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, TOO_LONG_TOKENS)), 40);
        ledger.atMost("a write by tokens unwritable, their array copied, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, LONE_TOKENS)), 40);
        ledger.atMost("isWritable of tokens unwritable, their array copied",
                () -> sink = HELD_REFUSALS.isWritable(LONE_TOKENS), 40);
    }
}
