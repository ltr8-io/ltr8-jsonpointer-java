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

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerFormat.Form;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code ltr8-jsonpointer/conformance/cases/}), every case judged through each entry point
 * of a {@link JsonPointerFormat} of the case's form and options and, where it sets none, of
 * {@link JsonPointerFormat#STANDARD} and {@link JsonPointerFormat#FRAGMENT}: every read, whole and over a range, of a
 * {@code String}, a {@code StringBuilder} and the octets of a {@code byte[]}, with the value function given at the read,
 * from its start and from one given, and the refusal bound to the format; the text as given, read and written; every
 * write of the value read and of the value made from its tokens, and by its tokens, each read again; the questions the
 * hub's README asks of every accepted case; and the array-index functions.
 */
class HubVectorsTest {

    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");
    private static final Map<String, Boolean> POINTER = Map.of("START", true, "ESCAPE", true, "ENCODING", true);
    private static final Map<String, Format> FORMATS = Map.of(
            "pointer", new Format(LENGTHS, POINTER, LENGTHS, Set.of("max_length")),
            "fragment", new Format(LENGTHS, Map.of("CHARACTER", true, "PERCENT", true, "START", true, "ESCAPE", true,
                    "ENCODING", true), LENGTHS, Set.of("max_length")),
            "array-index", new Format(Set.of(), Map.of(), Set.of()).writingNothing());

    // About a range: before it a supplementary character, so that a refusal's index is seen to count from the start of
    // the caller's buffer in its own unit; after it what would complete a surrogate pair, a UTF-8 sequence or a
    // percent-encoding cut short at the range's end, or be refused, were the range not its bound.
    private static final String BEFORE_TEXT = "a\uD83D\uDE00";
    private static final String AFTER_TEXT = "\uDC00~";
    private static final byte[] BEFORE_TEXT_OCTETS = BEFORE_TEXT.getBytes(StandardCharsets.UTF_8);
    private static final byte[] AFTER_TEXT_OCTETS = {(byte) 0xAC, '~'};
    private static final String BEFORE_FRAGMENT = "http://example.com/doc#";
    private static final String AFTER_FRAGMENT = "1F#";
    private static final String AROUND_TOKEN = "9";

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(3903, Map.of());

    /**
     * A refusal as the exception or a caller's function carries it: a reason and its index, or a constraint and its
     * figure.
     */
    private record Refused(Reason reason, int index, Constraint constraint, long bound) {

        static Refused of(JsonPointerParserException e) {
            return switch (e) {
                case JsonPointerSyntaxException syntax -> new Refused(syntax.reason(), syntax.index(), null, 0);
                case JsonPointerConstraintException length -> new Refused(null, 0, length.constraint(), length.bound());
            };
        }
    }

    /** What a told refusal throws, carrying what it was told. */
    private static final class Told extends RuntimeException {

        final Refused refused;
        final int from;
        final int to;

        Told(Refused refused, int from, int to) {
            super(null, null, false, false);
            this.refused = refused;
            this.from = from;
            this.to = to;
        }
    }

    private static final ReadRefusal TELLING = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return new Told(new Refused(reason, index, null, 0), from, to);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint) {
            long bound = constraint == Constraint.MAX_LENGTH ? format.maxLength() : format.minLength();
            return new Told(new Refused(null, 0, constraint, bound), from, to);
        }
    };

    private static final ReadRefusal NEVER = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            throw new AssertionError("the refusal was called");
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint) {
            throw new AssertionError("the refusal was called");
        }
    };

    /** The format of the case's form and options, {@code min_length} left out where {@code written} is read again. */
    private static JsonPointerFormat.Builder options(boolean fragment, Case c, boolean least) {
        JsonPointerFormat.Builder builder = JsonPointerFormat.builder().form(fragment ? Form.FRAGMENT : Form.TEXT);
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.integer(c.option("max_length")));
        }
        if (least && c.option("min_length") != null) {
            builder.minLength(HubSuite.integer(c.option("min_length")));
        }
        return builder;
    }

    /** The format of the greatest bound, which reads again a text written whatever its length. */
    private static JsonPointerFormat widest(boolean fragment) {
        return fragment ? JsonPointerFormat.builder().form(Form.FRAGMENT).maxLength(65_536).build()
                : JsonPointerFormat.builder().maxLength(8_192).build();
    }

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return HubSuite.tests("ltr8-jsonpointer", FORMATS, Set.of(), COUNTS, HubVectorsTest::judge);
    }

    private static List<String> judge(Case c) {
        List<String> differences = new ArrayList<>();
        if (c.format().equals("array-index")) {
            arrayIndex(c, differences);
            return differences;
        }
        boolean fragment = c.format().equals("fragment");
        if (c.refused() != null && c.refused().options()) {
            try {
                options(fragment, c, true).build();
                differences.add("the format was built, and the case refuses its options");
            } catch (IllegalArgumentException e) {
                // Refused, which is the whole of what the case asks.
            }
            return differences;
        }
        if (c.value() != null) {
            List<String> tokens = strings(c.value());
            if (c.refused() != null) {
                refusedTokens(fragment, tokens, c, differences);
                return differences;
            }
            made(tokens, differences);
            JsonPointerFormat again = widest(fragment);
            JsonPointerFormat standard = fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD;
            for (JsonPointer pointer : List.of(JsonPointer.of(tokens.toArray(String[]::new)), JsonPointer.of(tokens),
                    built(tokens))) {
                written(fragment, again, pointer, c.written(), differences);
                held(standard, pointer, c.written(), differences);
            }
            return differences;
        }
        read(c, fragment, "the format's ", options(fragment, c, true).build(), options(fragment, c, false).build(),
                differences);
        if (c.options() == null) {
            read(c, fragment, "the constant's ", fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD,
                    fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD, differences);
        }
        return differences;
    }

    /** Every read of the case's text, and of what is written of it, each difference under {@code whose} name. */
    private static void read(Case c, boolean fragment, String whose, JsonPointerFormat format,
                             JsonPointerFormat again, List<String> every) {
        List<String> differences = new ArrayList<>();
        List<Read> reads = new ArrayList<>();
        JsonPointerFormat telling = options(fragment, c, true).readRefusal(TELLING).build();
        if (c.input() != null) {
            text(c, fragment, format, telling, reads, differences);
            if (!lone(c.input())) {
                octets(c, fragment, format, telling, c.input().getBytes(StandardCharsets.UTF_8), c.input(), reads,
                        differences);
            }
            given(c, format, differences);
        } else {
            octets(c, fragment, format, telling, c.octets(), null, reads, differences);
        }
        for (Read read : reads) {
            read.judge(c, differences);
        }
        if (c.accepted() != null) {
            List<String> tokens = strings(c.accepted());
            made(tokens, differences);
            JsonPointer of = JsonPointer.of(tokens);
            if (c.input() != null) {
                JsonPointer read = format.readJsonPointer(c.input());
                writable(fragment, format, read, c.input(), c.written(), differences);
                written(fragment, again, read, c.written(), differences);
                held(format, read, c.written(), differences);
                derived(fragment, read, c.written(), differences);
                if (!read.equals(of)) {
                    differences.add("readJsonPointer read a pointer not equal to JsonPointer.of(" + show(tokens) + ")");
                }
            }
            written(fragment, again, of, c.written(), differences);
            held(format, of, c.written(), differences);
            derived(fragment, of, c.written(), differences);
        }
        differences.forEach(difference -> every.add(whose + difference));
    }

    /**
     * The write rule: the pointer read of {@code input} is one the format writes, save where a fragment's fewest
     * encodings, {@code written}, are fewer code points than the {@code minLength} given, though {@code input} is not.
     * The suite holds two such, {@code choice-length-limit.fragment.as-written.6} and {@code .7}.
     */
    private static void writable(boolean fragment, JsonPointerFormat format, JsonPointer read, String input,
            String written, List<String> differences) {
        if (format.isWritable(read)) {
            return;
        }
        if (!fragment || written.codePointCount(0, written.length()) >= format.minLength()
                || input.codePointCount(0, input.length()) < format.minLength()) {
            differences.add("the pointer read of " + HubSuite.show(input) + " is not writable, and no fragment's"
                    + " minLength accounts for it");
        }
    }

    /** The text as given: read as itself, and written as itself, or refused by the write as the read refuses it. */
    private static void given(Case c, JsonPointerFormat format, List<String> differences) {
        String text = c.input();
        StringBuilder sink = new StringBuilder("ab");
        try {
            String read = format.readString(text);
            if (read != text) {
                differences.add("readString(String) did not answer the String it was given");
            }
            if (!format.tryReadString(new StringBuilder(text)).equals(Optional.of(text))) {
                differences.add("tryReadString(StringBuilder) did not answer the text");
            }
            format.write(sink, text);
            same("write(StringBuilder, String)", "ab" + text, sink.toString(), differences);
            if (c.accepted() == null) {
                differences.add("readString accepted the text, expected " + expected(c));
            }
        } catch (JsonPointerParserException e) {
            refused("readString(String)", c, text, 0, false, Refused.of(e), differences);
            if (format.tryReadString(text).isPresent()) {
                differences.add("tryReadString accepted a text readString refused");
            }
            try {
                format.write(sink, text);
                differences.add("write(StringBuilder, String) wrote a text readString refused");
            } catch (JsonPointerParserException w) {
                refused("write(StringBuilder, String)", c, text, 0, false, Refused.of(w), differences);
                same("what a refused write(StringBuilder, String) appended", "ab", sink.toString(), differences);
            }
        }
    }

    /** The text as a {@code String} and a {@code StringBuilder}, whole and over a range of a larger text. */
    private static void text(Case c, boolean fragment, JsonPointerFormat format, JsonPointerFormat telling,
                             List<Read> reads, List<String> differences) {
        String text = c.input();
        String before = fragment ? BEFORE_FRAGMENT : BEFORE_TEXT;
        String buffer = before + text + (fragment ? AFTER_FRAGMENT : AFTER_TEXT);
        int from = before.length();
        int to = from + text.length();
        reads.add(new Read("readJsonPointer(String)", text, 0, false, () -> format.readJsonPointer(text).tokens()));
        reads.add(new Read("readJsonPointer(StringBuilder)", text, 0, false,
                () -> format.readJsonPointer(new StringBuilder(text)).tokens()));
        reads.add(new Read("readJsonPointer(String, from, to)", text, from, false,
                () -> format.readJsonPointer(buffer, from, to).tokens()));
        reads.add(new Read("readString(String, from, to)", text, from, false,
                () -> List.of(format.readString(buffer, from, to)), List.of(text)));
        reads.add(new Read("readValue(text, fold)", text, 0, false, () -> format.readValue(text, collect(null))));
        reads.add(new Read("readValue(text, start, fold)", text, 0, false,
                () -> format.readValue(text, new ArrayList<>(), collect(null))));
        reads.add(new Read("readValue(StringBuilder, from, to, fold)", text, from, false,
                () -> format.readValue(new StringBuilder(buffer), from, to, collect(null))));
        reads.add(new Read("readValue(String, from, to, start, fold)", text, from, false,
                () -> format.readValue(buffer, from, to, new ArrayList<>(), collect(null))));
        present("tryReadJsonPointer(String)", format.tryReadJsonPointer(text), c, differences);
        present("tryReadJsonPointer(String, from, to)", format.tryReadJsonPointer(buffer, from, to), c, differences);
        verdict("isValid(String)", format.isValid(text), c, differences);
        verdict("isValid(String, from, to)", format.isValid(buffer, from, to), c, differences);
        verdict("tryReadString(String, from, to)", format.tryReadString(buffer, from, to).isPresent(), c, differences);
        tried("tryReadValue(String, from, to, fold)", c,
                () -> refused(format).tryReadValue(buffer, from, to, collect(null)), differences);
        tried("tryReadValue(String, start, fold)", c,
                () -> refused(format).tryReadValue(text, new ArrayList<>(), collect(null)), differences);
        functions("readValue(text, fold), told", c, text, 0, 0, text.length(), false,
                calls -> telling.readValue(text, collect(calls)), differences);
        functions("readValue(StringBuilder, from, to, start, fold), told", c, text, from, from, to, false,
                calls -> telling.readValue(new StringBuilder(buffer), from, to, new ArrayList<>(), collect(calls)),
                differences);
        functions("readJsonPointer(String, from, to), told", c, text, from, from, to, false,
                calls -> telling.readJsonPointer(buffer, from, to).tokens(), differences);
    }

    /**
     * The octets, whole and over a range of a larger array. {@code text} is the text they are the UTF-8 of, whose
     * code-point index the case states, or null where the case states the octets and an octet index.
     */
    private static void octets(Case c, boolean fragment, JsonPointerFormat format, JsonPointerFormat telling,
                               byte[] octets, String text, List<Read> reads, List<String> differences) {
        byte[] before = fragment ? BEFORE_FRAGMENT.getBytes(StandardCharsets.US_ASCII) : BEFORE_TEXT_OCTETS;
        byte[] after = fragment ? AFTER_FRAGMENT.getBytes(StandardCharsets.US_ASCII) : AFTER_TEXT_OCTETS;
        byte[] buffer = new byte[before.length + octets.length + after.length];
        System.arraycopy(before, 0, buffer, 0, before.length);
        System.arraycopy(octets, 0, buffer, before.length, octets.length);
        System.arraycopy(after, 0, buffer, before.length + octets.length, after.length);
        int from = before.length;
        int to = from + octets.length;
        String kind = text == null ? "octets" : "UTF-8";
        reads.add(new Read("readJsonPointer(byte[] " + kind + ", 0, length)", text, 0, true,
                () -> format.readJsonPointer(octets, 0, octets.length).tokens()));
        reads.add(new Read("readJsonPointer(byte[] " + kind + ", from, to)", text, from, true,
                () -> format.readJsonPointer(buffer, from, to).tokens()));
        reads.add(new Read("readValue(byte[] " + kind + ", from, to, fold)", text, from, true,
                () -> format.readValue(buffer, from, to, collect(null))));
        reads.add(new Read("readValue(byte[] " + kind + ", from, to, start, fold)", text, from, true,
                () -> format.readValue(buffer, from, to, new ArrayList<>(), collect(null))));
        if (text != null) {
            reads.add(new Read("readString(byte[] " + kind + ", from, to)", text, from, true,
                    () -> List.of(format.readString(buffer, from, to)), List.of(text)));
        }
        present("tryReadJsonPointer(byte[] " + kind + ")", format.tryReadJsonPointer(buffer, from, to), c,
                differences);
        verdict("isValid(byte[] " + kind + ")", format.isValid(buffer, from, to), c, differences);
        verdict("tryReadString(byte[] " + kind + ")", format.tryReadString(buffer, from, to).isPresent(), c,
                differences);
        tried("tryReadValue(byte[] " + kind + ", from, to, fold)", c,
                () -> refused(format).tryReadValue(buffer, from, to, collect(null)), differences);
        tried("tryReadValue(byte[] " + kind + ", from, to, start, fold)", c,
                () -> refused(format).tryReadValue(buffer, from, to, new ArrayList<>(), collect(null)), differences);
        functions("readValue(byte[] " + kind + ", from, to, fold), told", c, text, from, from, to, true,
                calls -> telling.readValue(buffer, from, to, collect(calls)), differences);
        functions("readValue(byte[] " + kind + ", from, to, start, fold), told", c, text, from, from, to, true,
                calls -> telling.readValue(buffer, from, to, new ArrayList<>(), collect(calls)), differences);
    }

    /** The format of the same form and options, whose read refusal fails the test where it is called. */
    private static JsonPointerFormat refused(JsonPointerFormat format) {
        return same(format).readRefusal(NEVER).build();
    }

    /** A builder of {@code format}'s options, read back from its accessors, which answer what holds in it. */
    private static JsonPointerFormat.Builder same(JsonPointerFormat format) {
        return JsonPointerFormat.builder().form(format.form()).minLength(format.minLength())
                .maxLength(format.maxLength());
    }

    /** The bound in force that {@code constraint} names. */
    private static long bound(JsonPointerFormat format, Constraint constraint) {
        return constraint == Constraint.MIN_LENGTH ? format.minLength() : format.maxLength();
    }

    /**
     * A fold that collects the tokens it is handed, from a list of its own where a read is given none, counting its
     * calls where {@code calls} is given.
     */
    private static JsonPointerValue<List<String>> collect(int[] calls) {
        return JsonPointerValue.of(ArrayList::new, (tokens, token, from, to) -> {
            if (calls != null) {
                calls[0]++;
            }
            tokens.add(token.subSequence(from, to).toString());
            return tokens;
        });
    }

    /** A try read of a fold: the tokens, or empty. */
    private static void tried(String name, Case c, Supplier<Optional<List<String>>> call, List<String> differences) {
        Optional<List<String>> read;
        try {
            read = call.get();
        } catch (AssertionError e) {
            differences.add(name + " called the format's refusal");
            return;
        }
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read.get()) + ", expected " + expected(c));
        }
    }

    /** One raising entry point, whose index is turned to the case's unit as {@link #answered} says. */
    private record Read(String name, String text, int offset, boolean octets, Supplier<List<String>> call,
                        List<String> expected) {

        Read(String name, String text, int offset, boolean octets, Supplier<List<String>> call) {
            this(name, text, offset, octets, call, null);
        }

        void judge(Case c, List<String> differences) {
            List<String> tokens;
            try {
                tokens = call.get();
            } catch (JsonPointerParserException e) {
                refused(name, c, text, offset, octets, Refused.of(e), differences);
                return;
            } catch (RuntimeException e) {
                differences.add(name + " raised " + e + ", expected " + HubVectorsTest.expected(c));
                return;
            }
            List<String> wanted = expected != null ? expected : c.accepted() == null ? null : strings(c.accepted());
            if (c.accepted() == null) {
                differences.add(name + " accepted " + show(tokens) + ", expected " + HubVectorsTest.expected(c));
            } else if (!tokens.equals(wanted)) {
                differences.add(name + " read " + show(tokens) + ", expected " + show(wanted));
            }
        }
    }

    /** The option a case's length refusal names: the case's own, else the default of its form. */
    private static int figure(Case c, Constraint constraint) {
        Object option = c.option(constraint == Constraint.MAX_LENGTH ? "max_length" : "min_length");
        if (option != null) {
            return HubSuite.integer(option);
        }
        return constraint == Constraint.MIN_LENGTH ? 0 : c.format().equals("fragment") ? 8_192 : 1_024;
    }

    /**
     * The refusal worded for a report where it is not the case's, else null. A read of characters is held to the case's
     * code-point index; a read of octets to the octet index of it, which for a case of {@code octets} is the case's.
     */
    private static String answered(Case c, String text, int offset, boolean octets, Refused refused) {
        HubSuite.Refusal expected = c.refused();
        if (refused.constraint() != null) {
            String constraint = refused.constraint().name().toLowerCase(Locale.ROOT);
            return expected != null && constraint.equals(expected.constraint())
                    && refused.bound() == figure(c, refused.constraint()) ? null : constraint + " of " + refused.bound();
        }
        int at = refused.index() - offset;
        if (at < 0 || !octets && at > text.length()) {
            return refused.reason() + " at " + refused.index() + ", outside the text";
        }
        int index = octets ? at : Case.codePoints(text, at);
        Integer wanted = expected == null || expected.index() == null ? null
                : octets && text != null ? Integer.valueOf(Case.utf8(text, expected.index())) : expected.index();
        if (expected != null && refused.reason().name().equals(expected.reason()) && Objects.equals(index, wanted)) {
            return null;
        }
        return refused.reason() + " at " + (octets ? "octet " : "") + index;
    }

    private static void refused(String name, Case c, String text, int offset, boolean octets, Refused refused,
                                List<String> differences) {
        String answered = answered(c, text, offset, octets, refused);
        if (answered != null) {
            differences.add(name + " refused " + answered + ", expected " + expected(c));
        }
    }

    /**
     * A read through a format bound to a refusal that tells: the refusal receives what the exception would carry, and
     * the range it was given, and the fold is never called for a text refused.
     */
    private static void functions(String name, Case c, String text, int offset, int from, int to, boolean octets,
                                  Call call, List<String> differences) {
        int[] calls = new int[1];
        List<String> read;
        try {
            read = call.read(calls);
        } catch (Told told) {
            if (told.from != from || told.to != to) {
                differences.add(name + " handed its refusal the range [" + told.from + ", " + told.to + "), not ["
                        + from + ", " + to + ")");
            }
            refused(name, c, text, offset, octets, told.refused, differences);
            if (calls[0] != 0) {
                differences.add(name + " folded " + calls[0] + " tokens of a text it refused");
            }
            return;
        }
        if (c.accepted() == null) {
            differences.add(name + " accepted " + show(read) + ", expected " + expected(c));
        } else if (!read.equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read) + ", expected " + show(strings(c.accepted())));
        }
    }

    @FunctionalInterface
    private interface Call {
        List<String> read(int[] calls);
    }

    /**
     * A value whose token holds a lone surrogate, of which no pointer is made: each way of making one refuses, and so
     * does a write by its tokens. A writer's refusal is held to the verdict alone, the case's reason being its name for
     * why, so the refusal is the port's own {@code IllegalArgumentException} and carries no reason as data.
     */
    private static void refusedTokens(boolean fragment, List<String> tokens, Case c, List<String> differences) {
        JsonPointerFormat format = fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD;
        StringBuilder sink = new StringBuilder();
        List<Map.Entry<String, Supplier<Object>>> makers = List.of(
                Map.entry("JsonPointer.of(String...)", () -> JsonPointer.of(tokens.toArray(String[]::new))),
                Map.entry("JsonPointer.of(List)", () -> JsonPointer.of(tokens)),
                Map.entry("EMPTY.child(...)", () -> built(tokens)),
                Map.entry("write(StringBuilder, List)", () -> {
                    format.write(sink, tokens);
                    return sink;
                }));
        for (Map.Entry<String, Supplier<Object>> maker : makers) {
            try {
                Object made = maker.getValue().get();
                differences.add(maker.getKey() + " answered " + made + ", expected " + expected(c));
            } catch (IllegalArgumentException e) {
                // Refused, which is the whole of what the case asks of a writer.
            } catch (RuntimeException e) {
                differences.add(maker.getKey() + " raised " + e + ", expected " + expected(c));
            }
        }
        same("what a refused write(StringBuilder, List) appended", "", sink.toString(), differences);
        if (format.isWritable(tokens)) {
            differences.add("isWritable(List) answered true of tokens its write refuses");
        }
    }

    /**
     * The README's questions of an accepted pointer whose text or fragment is {@code written}: its parent's is that text
     * up to its last {@code /}, which no token writes, and the parent's child with the last token is the pointer.
     */
    private static void derived(boolean fragment, JsonPointer pointer, String written, List<String> differences) {
        if (!JsonPointer.EMPTY.text().isEmpty() || !JsonPointer.EMPTY.fragment().isEmpty()
                || !JsonPointer.of().text().isEmpty() || !JsonPointer.of(List.of()).equals(JsonPointer.EMPTY)) {
            differences.add("the pointer of no tokens is not the empty text");
        }
        List<String> tokens = pointer.tokens();
        if (tokens.isEmpty()) {
            return;
        }
        String what = show(tokens);
        JsonPointer parent = pointer.parent();
        String expected = written.substring(0, written.lastIndexOf('/'));
        same("the parent of " + what + ": " + (fragment ? "fragment()" : "text()"), expected,
                fragment ? parent.fragment() : parent.text(), differences);
        JsonPointer child = parent.child(tokens.getLast());
        if (!child.equals(pointer) || !child.text().equals(pointer.text())) {
            differences.add("the parent of " + what + " given its last token as a child is " + show(child.tokens()));
        }
    }

    /** The pointer of {@code tokens}, as each way of making one makes it, and what it answers of its tokens. */
    private static void made(List<String> tokens, List<String> differences) {
        JsonPointer of = JsonPointer.of(tokens.toArray(String[]::new));
        for (JsonPointer other : List.of(JsonPointer.of(tokens), built(tokens))) {
            if (!other.equals(of) || other.hashCode() != of.hashCode()) {
                differences.add("JsonPointer.of and child() make pointers that are not equal: " + show(tokens));
            }
        }
        if (!of.tokens().equals(tokens) || of.size() != tokens.size()) {
            differences.add("JsonPointer.of(" + show(tokens) + ").tokens() is " + show(of.tokens()));
        }
        for (int i = 0; i < tokens.size(); i++) {
            if (!of.token(i).equals(tokens.get(i))) {
                differences.add("token(" + i + ") is " + HubSuite.show(of.token(i)));
            }
        }
        if (!tokens.isEmpty() && !of.parent().equals(JsonPointer.of(tokens.subList(0, tokens.size() - 1)))) {
            differences.add("parent() of " + show(tokens) + " is " + show(of.parent().tokens()));
        }
    }

    private static JsonPointer built(List<String> tokens) {
        JsonPointer pointer = JsonPointer.EMPTY;
        for (String token : tokens) {
            pointer = pointer.child(token);
        }
        return pointer;
    }

    /**
     * Every write of the pointer by {@code format}, of the greatest bound, and the value's own text: each the case's,
     * and read back by the format to the same pointer. A pointer has one text and one fragment written, whatever the
     * length; the format of the greatest bound takes every one the suite writes.
     */
    private static void written(boolean fragment, JsonPointerFormat format, JsonPointer pointer, String expected,
                                List<String> differences) {
        String what = (fragment ? "fragment" : "text") + " of " + show(pointer.tokens());
        byte[] octets = expected.getBytes(fragment ? StandardCharsets.US_ASCII : StandardCharsets.UTF_8);
        same(what + ": " + (fragment ? "fragment()" : "text()"), expected, fragment ? pointer.fragment()
                : pointer.text(), differences);
        if (!fragment) {
            same(what + ": toString()", expected, pointer.toString(), differences);
        }
        int count = fragment ? pointer.fragmentOctets() : pointer.textOctets();
        if (count != octets.length) {
            differences.add(what + ": the count of octets is " + count + ", not " + octets.length);
        }
        StringBuilder sink = new StringBuilder("ab");
        format.write(sink, pointer);
        same(what + ": write(StringBuilder, JsonPointer)", "ab" + expected, sink.toString(), differences);
        sink.setLength(2);
        format.write(sink, pointer.tokens());
        same(what + ": write(StringBuilder, List)", "ab" + expected, sink.toString(), differences);
        if (!format.isWritable(pointer) || !format.isWritable(pointer.tokens())) {
            differences.add(what + ": isWritable answered false of a pointer written");
        }
        byte[] into = new byte[octets.length + 3];
        int end = format.write(into, 2, pointer);
        if (end != 2 + octets.length || !Arrays.equals(Arrays.copyOfRange(into, 2, 2 + octets.length), octets)) {
            differences.add(what + ": write(byte[], 2, JsonPointer) wrote "
                    + HubSuite.describe(Arrays.copyOfRange(into, 2, Math.max(2, Math.min(end, into.length))))
                    + " and returned " + end);
        }
        if (!format.readJsonPointer(expected).equals(pointer)) {
            differences.add(what + ": readJsonPointer(" + HubSuite.show(expected) + ") is another pointer");
        }
    }

    /**
     * The write of the pointer by {@code format}, of the case's options: the case's text where the format's read takes
     * it, and otherwise refused for what that read refuses it for, appending nothing.
     */
    private static void held(JsonPointerFormat format, JsonPointer pointer, String expected, List<String> differences) {
        String what = format.form() + " of " + show(pointer.tokens()) + " under " + bound(format, Constraint.MIN_LENGTH)
                + ".." + bound(format, Constraint.MAX_LENGTH);
        StringBuilder sink = new StringBuilder("ab");
        boolean writable = format.isWritable(pointer);
        if (format.isValid(expected)) {
            format.write(sink, pointer);
            same(what + ": write(StringBuilder, JsonPointer)", "ab" + expected, sink.toString(), differences);
            if (!writable) {
                differences.add(what + ": isWritable answered false of a pointer written");
            }
            return;
        }
        Constraint read = ((JsonPointerConstraintException) assertRefused(() -> format.readJsonPointer(expected)))
                .constraint();
        JsonPointerParserException refused = assertRefused(() -> format.write(sink, pointer));
        if (!(refused instanceof JsonPointerConstraintException length) || length.constraint() != read
                || length.bound() != bound(format, read) || writable) {
            differences.add(what + ": the write refused " + refused.getMessage() + " and isWritable answered "
                    + writable + ", where the read of the text refuses " + read);
        }
        same(what + ": what a refused write appended", "ab", sink.toString(), differences);
        byte[] into = new byte[expected.length() * 4 + 4];
        assertRefused(() -> format.write(into, 0, pointer));
        if (into[0] != 0) {
            differences.add(what + ": a refused write(byte[], 0, JsonPointer) wrote into the array");
        }
        handed(format, pointer, expected, read, what, differences);
    }

    /** The exception {@link #HANDED} answers, holding what the write's refusal was handed. */
    private static final class Handed extends RuntimeException {

        final Object value;
        final JsonPointerFormat format;
        final Constraint constraint;
        final long bound;

        Handed(Object value, JsonPointerFormat format, Constraint constraint, long bound) {
            super(null, null, false, false);
            this.value = value;
            this.format = format;
            this.constraint = constraint;
            this.bound = bound;
        }
    }

    private static final WriteRefusal HANDED = new WriteRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, JsonPointerFormat format, Reason reason, int index) {
            return new IllegalStateException("a write refused for its length was refused for its syntax");
        }

        @Override
        public RuntimeException length(CharSequence text, JsonPointerFormat format, Constraint constraint) {
            long bound = constraint == Constraint.MAX_LENGTH ? format.maxLength() : format.minLength();
            return new Handed(text, format, constraint, bound);
        }

        @Override
        public RuntimeException length(JsonPointer pointer, JsonPointerFormat format, Constraint constraint) {
            long bound = constraint == Constraint.MAX_LENGTH ? format.maxLength() : format.minLength();
            return new Handed(pointer, format, constraint, bound);
        }

        @Override
        public RuntimeException length(List<? extends CharSequence> tokens, JsonPointerFormat format,
                Constraint constraint) {
            long bound = constraint == Constraint.MAX_LENGTH ? format.maxLength() : format.minLength();
            return new Handed(tokens, format, constraint, bound);
        }
    };

    /**
     * Each refused write hands its refusal what it was asked to write, the very object, with the constraint and the
     * bound the read of the text refuses: the pointer, into a {@code StringBuilder} and a {@code byte[]}; the pointer's
     * tokens, by parts; and the text, as a {@code String}.
     */
    private static void handed(JsonPointerFormat options, JsonPointer pointer, String expected, Constraint read,
            String what, List<String> differences) {
        JsonPointerFormat format = same(options).writeRefusal(HANDED).build();
        long bound = bound(format, read);
        List<String> tokens = pointer.tokens();
        Map<String, Runnable> writes = new LinkedHashMap<>();
        writes.put("write(StringBuilder, JsonPointer)", () -> format.write(new StringBuilder(), pointer));
        writes.put("write(byte[], int, JsonPointer)", () -> format.write(new byte[8], 0, pointer));
        writes.put("write(StringBuilder, List)", () -> format.write(new StringBuilder(), tokens));
        writes.put("write(StringBuilder, String)", () -> format.write(new StringBuilder(), expected));
        Map<String, Object> given = Map.of("write(StringBuilder, JsonPointer)", pointer,
                "write(byte[], int, JsonPointer)", pointer, "write(StringBuilder, List)", tokens,
                "write(StringBuilder, String)", expected);
        for (Map.Entry<String, Runnable> write : writes.entrySet()) {
            try {
                write.getValue().run();
                differences.add(what + ": " + write.getKey() + " was not refused");
            } catch (Handed handed) {
                if (handed.value != given.get(write.getKey()) || handed.format != format || handed.constraint != read
                        || handed.bound != bound) {
                    differences.add(what + ": " + write.getKey() + "'s refusal was handed " + handed.constraint + " "
                            + handed.bound + " and not what it was asked to write");
                }
            }
        }
    }

    private static JsonPointerParserException assertRefused(Runnable call) {
        try {
            call.run();
        } catch (JsonPointerParserException e) {
            return e;
        }
        throw new AssertionError("not refused");
    }

    /** Section 4's three questions of a token, whole and over a range of a larger text. */
    private static void arrayIndex(Case c, List<String> differences) {
        String token = c.input();
        Map<?, ?> answer = (Map<?, ?>) c.accepted();
        boolean isIndex = (Boolean) answer.get("array_index");
        boolean afterLast = (Boolean) answer.get("after_last");
        long value = answer.containsKey("value") ? HubSuite.longValue(answer.get("value")) : -1;
        String buffer = AROUND_TOKEN + token + AROUND_TOKEN;
        int from = AROUND_TOKEN.length();
        int to = from + token.length();
        same("isArrayIndex(token)", isIndex, JsonPointer.isArrayIndex(token), differences);
        same("isArrayIndex(String, from, to)", isIndex, JsonPointer.isArrayIndex(buffer, from, to), differences);
        same("arrayIndex(token)", value, JsonPointer.arrayIndex(token), differences);
        same("arrayIndex(String, from, to)", value, JsonPointer.arrayIndex(buffer, from, to), differences);
        same("isAfterLast(token)", afterLast, JsonPointer.isAfterLast(token), differences);
        same("isAfterLast(String, from, to)", afterLast, JsonPointer.isAfterLast(buffer, from, to), differences);
    }

    private static String expected(Case c) {
        return c.accepted() != null ? "the tokens " + show(strings(c.accepted())) : HubSuite.expected(c.refused());
    }

    private static void present(String name, Optional<JsonPointer> read, Case c, List<String> differences) {
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().tokens().equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read.get().tokens()) + ", expected " + expected(c));
        }
    }

    private static void verdict(String name, boolean answered, Case c, List<String> differences) {
        if (answered != (c.accepted() != null)) {
            differences.add(name + " answered " + answered + ", expected " + expected(c));
        }
    }

    private static void same(String name, Object expected, Object answered, List<String> differences) {
        if (!expected.equals(answered)) {
            differences.add(HubSuite.differs(name + " answered", expected, answered));
        }
    }

    private static List<String> strings(Object tokens) {
        return ((List<?>) tokens).stream().map(String.class::cast).toList();
    }

    private static String show(List<String> tokens) {
        return tokens.stream().map(HubSuite::show).toList().toString();
    }

    /** Whether the text holds a lone surrogate, which no UTF-8 encodes. */
    private static boolean lone(String text) {
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (Character.isHighSurrogate(ch) && i + 1 < text.length() && Character.isLowSurrogate(text.charAt(i + 1))) {
                i++;
            } else if (Character.isSurrogate(ch)) {
                return true;
            }
        }
        return false;
    }
}
