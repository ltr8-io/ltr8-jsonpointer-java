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
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a read and a write of a {@link JsonPointerFormat} allocate: a read beyond the {@link JsonPointer} it returns,
 * its array and its tokens, made as the read makes them, and a write into a destination of room enough. The README's
 * tables state these figures, and this test holds each as a ceiling.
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
    private static final JsonPointerFormat HELD_REFUSALS = JsonPointerFormat.builder().readRefusal(new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return ANSWER;
        }
    }).writeRefusal(new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, Reason reason, int index) {
            return ANSWER;
        }

        @Override
        public RuntimeException length(Constraint constraint, int bound) {
            return ANSWER;
        }
    }).maxLength(20).build();

    private static final JsonPointer POINTER = JsonPointerFormat.STANDARD.readJsonPointer(TEXT);
    private static final JsonPointer UNHELD = JsonPointer.of("foo", "a/b", "é");
    private static final JsonPointer TOO_LONG = JsonPointer.of("0123456789", "0123456789");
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
        ledger.none("readString of a whole String", () -> sink = TEXT_FORMAT.readString(TEXT));
        ledger.none("tryReadString refused", () -> sink = TEXT_FORMAT.tryReadString(REFUSED));
    }

    @Test
    void octets() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JsonPointerFormat, the text in octets");
        Runnable unheld = value(FOO_OCTETS, ZERO_OCTETS, null);
        ledger.noneBeyond("readJsonPointer byte[]", () -> sink = TEXT_FORMAT.readJsonPointer(OCTETS, FROM, TO),
                unheld);
        ledger.none("isValid byte[]", () -> sink = TEXT_FORMAT.isValid(OCTETS, FROM, TO));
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
        ledger.none("tryReadValue refused", () -> sink = TEXT_FORMAT.tryReadValue(REFUSED, SAME));
        ledger.none("tryReadValue refused for its length", () -> sink = TEXT_FORMAT.tryReadValue(LONG, SAME));
        ledger.none("readValue refused, a held exception", () -> caught(() -> HELD_REFUSALS.readValue(REFUSED, SAME)));
        ledger.none("readJsonPointer refused, a held exception", () -> caught(() -> HELD_REFUSALS.readJsonPointer(
                REFUSED)));
        ledger.none("readJsonPointer refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.readJsonPointer(LONG)));
        ledger.atMost("readJsonPointer byte[] refused, a held exception",
                () -> caught(() -> HELD_REFUSALS.readJsonPointer(REFUSED_OCTETS, FROM, REFUSED_TO)), 16);
    }

    /** What is written into a destination of room enough allocates nothing, and a refused write nothing either. */
    @Test
    void writes() {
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
        ledger.none("violation", () -> sink = TEXT_FORMAT.violation(UNHELD));
        ledger.none("a write refused for its length, a held exception",
                () -> caught(() -> HELD_REFUSALS.write(WRITTEN_BUILDER, TOO_LONG)));
    }
}
