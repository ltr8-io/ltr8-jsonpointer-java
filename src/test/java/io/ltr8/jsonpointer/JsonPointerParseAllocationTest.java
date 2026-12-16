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
import java.util.function.Supplier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * What a parse of a pointer allocates: on success, beyond the {@link JsonPointer} it returns, its array and its
 * tokens; on a refusal, by the throwing form and by the forms that do not throw. The README's tables state these
 * figures, and this test holds each as a ceiling.
 *
 * <p>The value is built directly by the constructor, with the same text held, over the same tokens each made as the
 * parse makes it, a range of a text copied or octets decoded, so what is left is what the parse allocates and drops.
 * The JDK's decoder allocates more on some versions than on others, and the value made through it counts it.
 */
class JsonPointerParseAllocationTest {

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
    private static final StringBuilder LONG_BUILDER = new StringBuilder(LONG);
    private static final byte[] LONG_OCTETS = LONG.getBytes(StandardCharsets.US_ASCII);
    private static final String ENCODED = "/c%25d/0";
    private static final String FRAGMENT_REFUSED = "/foo/%2";
    private static final String BEYOND_ASCII = "/f\u00E9\u00E9/0\uD83D\uDE00";
    private static final byte[] BEYOND_ASCII_OCTETS = BEYOND_ASCII.getBytes(StandardCharsets.UTF_8);
    private static final String LONE = "/f\u00E9\u00E9/0\uD83D";
    private static final byte[] NO_UTF8_EARLY = "/a\u00E9".getBytes(StandardCharsets.ISO_8859_1);
    private static final byte[] NO_UTF8_LATE = ("/" + "a".repeat(200) + "\u00E9").getBytes(StandardCharsets.ISO_8859_1);

    private static final Supplier<String> FOO = copied("foo");
    private static final Supplier<String> ZERO = copied("0");
    private static final Supplier<String> A_B = copied("a/b");
    private static final Supplier<String> FOO_OCTETS = decoded("foo", StandardCharsets.ISO_8859_1);
    private static final Supplier<String> ZERO_OCTETS = decoded("0", StandardCharsets.ISO_8859_1);
    private static final Supplier<String> C_D_DECODED = decoded("c%d", StandardCharsets.UTF_8);

    /** A value function that captures nothing and returns the value it is given, and a refusal returning one held. */
    private static final Object HELD = new Object();
    private static final JsonPointerValue<Object> SAME = JsonPointerValue.of(() -> HELD, (value, token, from, to) -> value);
    private static final JsonPointerRefusal<Object> SENTINEL = new JsonPointerRefusal<>() {

        @Override
        public Object syntax(CharSequence text, int from, int to, Reason reason, int index) {
            return HELD;
        }

        @Override
        public Object length(CharSequence text, int from, int to, Constraint constraint, int bound) {
            return HELD;
        }
    };
    private static final JsonPointerParser<Object> FOLD = JsonPointer.parser().reading(SAME, SENTINEL).build();
    private static final JsonPointerParser<Object> FRAGMENT_FOLD = JsonPointer.fragmentParser().reading(SAME, SENTINEL)
            .build();
    private static final JsonPointerParser<Object> THROWING_FOLD = JsonPointer.parser()
            .reading(SAME, JsonPointerRefusal.throwing()).build();

    /** The README's validating parser: its refusal keeps the reason and the index where the caller holds them. */
    private static Enum<?> whyCode;
    private static int whyIndex;
    private static final JsonPointerParser<Boolean> VALID = JsonPointer.parser()
            .reading(JsonPointerValue.of(() -> Boolean.TRUE, (ok, token, from, to) -> ok), JsonPointerRefusal.of(
                    (text, from, to, reason, index) -> {
                        whyCode = reason;
                        whyIndex = index;
                        return Boolean.FALSE;
                    },
                    (text, from, to, constraint, bound) -> {
                        whyCode = constraint;
                        return Boolean.FALSE;
                    }))
            .build();

    private static final JsonPointer POINTER = JsonPointer.parse(TEXT);
    private static final JsonPointer UNHELD = JsonPointer.of("foo", "a/b", "é");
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

    @Test
    void text() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JSON Pointer, the text");
        Runnable held = value(FOO, ZERO, TEXT);
        Runnable unheld = value(FOO, ZERO, null);
        ledger.noneBeyond("JsonPointer.parse \"" + TEXT + "\"", () -> sink = JsonPointer.parse(TEXT), held);
        ledger.noneBeyond("JsonPointer.parse ranged", () -> sink = JsonPointer.parse(IN_BUFFER, FROM, TO), unheld);
        ledger.noneBeyond("JsonPointer.parse StringBuilder", () -> sink = JsonPointer.parse(BUILDER), unheld);
        ledger.beyondAtMost("JsonPointer.tryParse", () -> sink = JsonPointer.tryParse(TEXT), held, 16);
        ledger.beyondAtMost("JsonPointer.tryParse ranged", () -> sink = JsonPointer.tryParse(IN_BUFFER, FROM, TO),
                unheld, 16);
        ledger.none("JsonPointer.isValid", () -> sink = JsonPointer.isValid(TEXT));
        ledger.none("JsonPointer.isValid ranged", () -> sink = JsonPointer.isValid(IN_BUFFER, FROM, TO));
        ledger.none("JsonPointer.isValid beyond ASCII", () -> sink = JsonPointer.isValid(BEYOND_ASCII));
        ledger.none("JsonPointer.isValid refused, a lone surrogate", () -> sink = JsonPointer.isValid(LONE));
        ledger.beyondAtMost("JsonPointer.parse \"" + ESCAPED + "\"", () -> sink = JsonPointer.parse(ESCAPED),
                value(A_B, ZERO, ESCAPED), 48);
        ledger.throwsAtMost("JsonPointer.parse refused \"" + REFUSED + "\"", JsonPointerSyntaxException.class,
                () -> sink = JsonPointer.parse(REFUSED), 2880);
        ledger.none("JsonPointer.tryParse refused", () -> sink = JsonPointer.tryParse(REFUSED));
        ledger.none("JsonPointer.isValid refused", () -> sink = JsonPointer.isValid(REFUSED));
        ledger.none("the empty pointer", () -> sink = JsonPointer.parse(""));
        ledger.throwsAtMost("JsonPointer.parse refused for its length", JsonPointerConstraintException.class,
                () -> sink = JsonPointer.parse(LONG), 2896);
        ledger.none("JsonPointer.tryParse refused for its length", () -> sink = JsonPointer.tryParse(LONG_BUILDER));
        ledger.none("JsonPointer.isValid refused for its length", () -> sink = JsonPointer.isValid(LONG));
        ledger.none("JsonPointer.isValid byte[] refused for its length",
                () -> sink = JsonPointer.isValid(LONG_OCTETS, 0, LONG_OCTETS.length));
    }

    @Test
    void octets() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JSON Pointer, the text in octets");
        Runnable unheld = value(FOO_OCTETS, ZERO_OCTETS, null);
        ledger.noneBeyond("JsonPointer.parse byte[]", () -> sink = JsonPointer.parse(OCTETS, FROM, TO), unheld);
        ledger.beyondAtMost("JsonPointer.tryParse byte[]", () -> sink = JsonPointer.tryParse(OCTETS, FROM, TO),
                unheld, 16);
        ledger.none("JsonPointer.isValid byte[]", () -> sink = JsonPointer.isValid(OCTETS, FROM, TO));
        ledger.throwsAtMost("JsonPointer.parse byte[] refused", JsonPointerSyntaxException.class,
                () -> sink = JsonPointer.parse(REFUSED_OCTETS, FROM, REFUSED_TO), 2896);
        ledger.none("JsonPointer.tryParse byte[] refused",
                () -> sink = JsonPointer.tryParse(REFUSED_OCTETS, FROM, REFUSED_TO));
        ledger.none("JsonPointer.isValid byte[] refused",
                () -> sink = JsonPointer.isValid(REFUSED_OCTETS, FROM, REFUSED_TO));
        ledger.none("JsonPointer.isValid byte[] beyond ASCII",
                () -> sink = JsonPointer.isValid(BEYOND_ASCII_OCTETS, 0, BEYOND_ASCII_OCTETS.length));
        ledger.none("JsonPointer.isValid byte[] refused, no UTF-8 at index 2",
                () -> sink = JsonPointer.isValid(NO_UTF8_EARLY, 0, NO_UTF8_EARLY.length));
        ledger.atMost("JsonPointer.isValid byte[] refused, no UTF-8 at index 201",
                () -> sink = JsonPointer.isValid(NO_UTF8_LATE, 0, NO_UTF8_LATE.length), 16);
    }

    @Test
    void fragment() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JSON Pointer, the fragment");
        Runnable unheld = value(FOO, ZERO, null);
        ledger.noneBeyond("JsonPointer.parseFragment \"" + TEXT + "\"", () -> sink = JsonPointer.parseFragment(TEXT),
                unheld);
        ledger.noneBeyond("JsonPointer.parseFragment byte[]",
                () -> sink = JsonPointer.parseFragment(OCTETS, FROM, TO), value(FOO_OCTETS, ZERO_OCTETS, null));
        ledger.beyondAtMost("JsonPointer.tryParseFragment", () -> sink = JsonPointer.tryParseFragment(TEXT), unheld,
                16);
        ledger.none("JsonPointer.isValidFragment", () -> sink = JsonPointer.isValidFragment(TEXT));
        ledger.none("JsonPointer.isValidFragment byte[]", () -> sink = JsonPointer.isValidFragment(OCTETS, FROM, TO));
        ledger.beyondAtMost("JsonPointer.parseFragment \"" + ENCODED + "\"",
                () -> sink = JsonPointer.parseFragment(ENCODED), value(C_D_DECODED, ZERO, null), 24);
        ledger.throwsAtMost("JsonPointer.parseFragment refused \"" + FRAGMENT_REFUSED + "\"",
                JsonPointerSyntaxException.class, () -> sink = JsonPointer.parseFragment(FRAGMENT_REFUSED), 2896);
        ledger.none("JsonPointer.tryParseFragment refused",
                () -> sink = JsonPointer.tryParseFragment(FRAGMENT_REFUSED));
        ledger.none("JsonPointer.isValidFragment refused", () -> sink = JsonPointer.isValidFragment(FRAGMENT_REFUSED));
    }

    /**
     * A parser bound to functions that capture nothing and return what they hold: a parse of tokens handed in place
     * allocates nothing over a {@link CharSequence}, from the fold's start or from one given, and over octets the one
     * view it hands them in.
     */
    @Test
    void callerFunctions() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JSON Pointer, the caller's functions");
        ledger.none("a fold's parse", () -> sink = FOLD.parse(TEXT));
        ledger.none("a fold's parse ranged", () -> sink = FOLD.parse(IN_BUFFER, FROM, TO));
        ledger.none("a fold's parse StringBuilder", () -> sink = FOLD.parse(BUILDER));
        ledger.none("a fold's parse from a start", () -> sink = FOLD.parse(TEXT, HELD));
        ledger.none("a fold's parse ranged from a start", () -> sink = FOLD.parse(IN_BUFFER, FROM, TO, HELD));
        ledger.none("a fold's parse StringBuilder from a start", () -> sink = FOLD.parse(BUILDER, HELD));
        ledger.none("a fragment fold's parse", () -> sink = FRAGMENT_FOLD.parse(TEXT));
        ledger.none("a fragment fold's parse ranged", () -> sink = FRAGMENT_FOLD.parse(IN_BUFFER, FROM, TO));
        ledger.none("a fragment fold's parse StringBuilder", () -> sink = FRAGMENT_FOLD.parse(BUILDER));
        ledger.none("a fragment fold's parse from a start", () -> sink = FRAGMENT_FOLD.parse(TEXT, HELD));
        ledger.none("a fragment fold's parse ranged from a start",
                () -> sink = FRAGMENT_FOLD.parse(IN_BUFFER, FROM, TO, HELD));
        ledger.none("a fragment fold's parse StringBuilder from a start",
                () -> sink = FRAGMENT_FOLD.parse(BUILDER, HELD));
        ledger.atMost("a fold's parse byte[]", () -> sink = FOLD.parse(OCTETS, FROM, TO), 16);
        ledger.atMost("a fold's parse byte[] from a start", () -> sink = FOLD.parse(OCTETS, FROM, TO, HELD), 16);
        ledger.atMost("a fragment fold's parse byte[]", () -> sink = FRAGMENT_FOLD.parse(OCTETS, FROM, TO), 16);
        ledger.atMost("a fragment fold's parse byte[] from a start",
                () -> sink = FRAGMENT_FOLD.parse(OCTETS, FROM, TO, HELD), 16);
        ledger.atMost("a fold's tryParse", () -> sink = FOLD.tryParse(TEXT), 16);
        ledger.atMost("a fold's tryParse ranged", () -> sink = FOLD.tryParse(IN_BUFFER, FROM, TO), 16);
        ledger.atMost("a fold's tryParse StringBuilder", () -> sink = FOLD.tryParse(BUILDER), 16);
        ledger.atMost("a fragment fold's tryParse", () -> sink = FRAGMENT_FOLD.tryParse(TEXT), 16);
        ledger.none("a fold's tryParse refused", () -> sink = FOLD.tryParse(REFUSED));
        ledger.none("a fold's tryParse refused for its length", () -> sink = FOLD.tryParse(LONG));
        ledger.none("a fold's isValid", () -> sink = FOLD.isValid(TEXT));
        ledger.none("a fold's parse refused, a held sentinel", () -> sink = FOLD.parse(REFUSED));
        ledger.none("a fold's parse refused from a start, a held sentinel", () -> sink = FOLD.parse(REFUSED, HELD));
        ledger.none("a fragment fold's parse refused, a held sentinel",
                () -> sink = FRAGMENT_FOLD.parse(FRAGMENT_REFUSED));
        ledger.none("a fold's parse refused for its length, a held sentinel", () -> sink = FOLD.parse(LONG));
        ledger.atMost("a fold's parse byte[] refused for its length, a held sentinel",
                () -> sink = FOLD.parse(LONG_OCTETS, 0, LONG_OCTETS.length), 16);
        ledger.atMost("a fold's parse byte[] refused, a held sentinel",
                () -> sink = FOLD.parse(REFUSED_OCTETS, FROM, REFUSED_TO), 16);
        ledger.atMost("a fold's parse byte[] refused from a start, a held sentinel",
                () -> sink = FOLD.parse(REFUSED_OCTETS, FROM, REFUSED_TO, HELD), 16);
        ledger.throwsAtMost("a fold's parse refused, throwing()", JsonPointerSyntaxException.class,
                () -> sink = THROWING_FOLD.parse(REFUSED), 2880);
        ledger.none("a validating parser", () -> sink = VALID.parse(TEXT));
        ledger.none("a validating parser ranged", () -> sink = VALID.parse(IN_BUFFER, FROM, TO));
        ledger.none("a validating parser StringBuilder", () -> sink = VALID.parse(BUILDER));
        ledger.none("a validating parser refused", () -> sink = VALID.parse(REFUSED));
        ledger.none("a validating parser refused for its length", () -> sink = VALID.parse(LONG));
    }

    /** What is written into the caller's buffer, and what is read off the value, allocates nothing. */
    @Test
    void writersAndTheValue() {
        AllocationProbe.Ledger ledger = new AllocationProbe.Ledger("JSON Pointer, written and read off");
        ledger.none("writeText byte[]", () -> sink = UNHELD.writeText(WRITTEN, 1));
        ledger.none("writeFragment byte[]", () -> sink = UNHELD.writeFragment(WRITTEN, 1));
        ledger.none("writeText StringBuilder with room", () -> {
            WRITTEN_BUILDER.setLength(0);
            UNHELD.writeText(WRITTEN_BUILDER);
        });
        ledger.none("textOctets", () -> sink = UNHELD.textOctets());
        ledger.none("fragmentOctets", () -> sink = UNHELD.fragmentOctets());
        ledger.none("text() held", () -> sink = POINTER.text());
        ledger.none("size, token", () -> sink = POINTER.token(POINTER.size() - 1));
        ledger.none("arrayIndex", () -> sink = JsonPointer.arrayIndex(TEXT, 5, 6) + 0);
    }
}
