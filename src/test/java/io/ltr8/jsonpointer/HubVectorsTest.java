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

import io.ltr8.jsonpointer.HubWrites.Answer;
import io.ltr8.jsonpointer.HubWrites.Answering;
import io.ltr8.jsonpointer.HubWrites.Judged;
import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerFormat.Form;
import io.ltr8.jsonpointer.JsonPointerFormat.ReadRefusal;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import io.ltr8.vectors.HubSuite.Judge;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code ltr8-jsonpointer/conformance/cases/}), at version 3 of the case format, every
 * case judged through each entry point of a {@link JsonPointerFormat} of the case's form and options and, where it
 * sets none, of {@link JsonPointerFormat#STANDARD} and {@link JsonPointerFormat#FRAGMENT}: every read, whole and over a
 * range, of a {@code String}, a {@code StringBuilder} and the octets of a {@code byte[]}, with the value function given
 * at the read, from its start and from one given, and the refusal bound to the format, each refusal's reason and index,
 * or its constraint, count and bound; the text as given, read and written; every write of the value read and of a
 * {@code value} under the case's options, of the pointer, its tokens, its text and into a {@code byte[]}, and the check
 * of each, through the library's refusal and a caller's ({@link HubWrites}); the questions the hub's README asks of
 * every accepted case; and the array-index functions.
 */
class HubVectorsTest {

    private static final String HUB = "ltr8-jsonpointer";
    private static final Set<String> LENGTHS = Set.of("min_length", "max_length");
    /** The writer's reasons of {@code pointer} and {@code fragment}, the README's The writer's reasons. */
    static final Set<String> WRITER_REASONS = Set.of("LONE_SURROGATE");
    static final Map<String, Format> FORMATS = Map.of(
            "pointer", new Format(LENGTHS, Map.of("START", true, "ESCAPE", true, "ENCODING", true), LENGTHS,
                    Set.of("max_length")).writer(WRITER_REASONS, Set.of()),
            "fragment", new Format(LENGTHS, Map.of("CHARACTER", true, "PERCENT", true, "START", true, "ESCAPE", true,
                    "ENCODING", true), LENGTHS, Set.of("max_length")).writer(WRITER_REASONS, Set.of()),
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

    /** The texts before and after each range read, of characters and of octets, none of them empty. */
    static final List<String> AROUND = List.of(BEFORE_TEXT, AFTER_TEXT, BEFORE_FRAGMENT, AFTER_FRAGMENT,
            new String(BEFORE_TEXT_OCTETS, StandardCharsets.ISO_8859_1),
            new String(AFTER_TEXT_OCTETS, StandardCharsets.ISO_8859_1));

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    static final Counts COUNTS = new Counts(4031, Map.of());
    /** The cases of the suite at {@code SUITE_PIN} that state a count, each compared. It changes with the pin. */
    static final int COUNTED = 148;
    /** The spellings out of bounds of the suite at {@code SUITE_PIN}, as its README lists them. It changes with the pin. */
    static final int OUT_OF_BOUNDS = 2;

    /**
     * How often the suite at {@code SUITE_PIN} asks each of the format's entry points, by the name {@link Entries}
     * counts. It changes with the pin.
     */
    static final Map<String, Integer> ASKED = Map.ofEntries(
            Map.entry("isValid(CharSequence)[String]", 5_292),
            Map.entry("isValid(CharSequence, int, int)[Recording]", 5_292),
            Map.entry("isValid(CharSequence, int, int)[String]", 5_292),
            Map.entry("isValid(byte[], int, int)", 6_112),
            Map.entry("isWritable(CharSequence)[String]", 12_296),
            Map.entry("isWritable(JsonPointer)", 6_138),
            Map.entry("isWritable(List)", 6_234),
            Map.entry("readJsonPointer(CharSequence)[StringBuilder]", 5_292),
            Map.entry("readJsonPointer(CharSequence)[String]", 9_714),
            Map.entry("readJsonPointer(CharSequence, int, int)[Recording]", 10_584),
            Map.entry("readJsonPointer(CharSequence, int, int)[String]", 10_584),
            Map.entry("readJsonPointer(byte[], int, int)", 12_224),
            Map.entry("readString(CharSequence)[String]", 5_292),
            Map.entry("readString(CharSequence, int, int)[Recording]", 5_292),
            Map.entry("readString(CharSequence, int, int)[String]", 5_292),
            Map.entry("readString(byte[], int, int)", 6_112),
            Map.entry("readValue(CharSequence, JsonPointerValue)[String]", 10_584),
            Map.entry("readValue(CharSequence, Object, JsonPointerValue)[String]", 5_292),
            Map.entry("readValue(CharSequence, int, int, JsonPointerValue)[Recording]", 5_292),
            Map.entry("readValue(CharSequence, int, int, JsonPointerValue)[String]", 5_292),
            Map.entry("readValue(CharSequence, int, int, Object, JsonPointerValue)[Recording]", 10_584),
            Map.entry("readValue(CharSequence, int, int, Object, JsonPointerValue)[String]", 10_584),
            Map.entry("readValue(byte[], int, int, JsonPointerValue)", 12_224),
            Map.entry("readValue(byte[], int, int, Object, JsonPointerValue)", 12_224),
            Map.entry("tryReadJsonPointer(CharSequence)[String]", 5_292),
            Map.entry("tryReadJsonPointer(CharSequence, int, int)[Recording]", 5_292),
            Map.entry("tryReadJsonPointer(CharSequence, int, int)[String]", 5_292),
            Map.entry("tryReadJsonPointer(byte[], int, int)", 6_112),
            Map.entry("tryReadString(CharSequence)[StringBuilder]", 5_292),
            Map.entry("tryReadString(CharSequence, int, int)[Recording]", 5_292),
            Map.entry("tryReadString(CharSequence, int, int)[String]", 5_292),
            Map.entry("tryReadString(byte[], int, int)", 6_112),
            Map.entry("tryReadValue(CharSequence, JsonPointerValue)[String]", 5_292),
            Map.entry("tryReadValue(CharSequence, Object, JsonPointerValue)[String]", 5_292),
            Map.entry("tryReadValue(CharSequence, int, int, JsonPointerValue)[Recording]", 5_292),
            Map.entry("tryReadValue(CharSequence, int, int, JsonPointerValue)[String]", 5_292),
            Map.entry("tryReadValue(CharSequence, int, int, Object, JsonPointerValue)[Recording]", 5_292),
            Map.entry("tryReadValue(CharSequence, int, int, Object, JsonPointerValue)[String]", 5_292),
            Map.entry("tryReadValue(byte[], int, int, JsonPointerValue)", 6_112),
            Map.entry("tryReadValue(byte[], int, int, Object, JsonPointerValue)", 6_112),
            Map.entry("write(StringBuilder, JsonPointer)", 6_138),
            Map.entry("write(StringBuilder, List)", 6_234),
            Map.entry("write(StringBuilder, String)", 12_296),
            Map.entry("write(byte[], int, JsonPointer)", 6_138));

    private static final String FORMATS_OWN = "the format's ";
    private static final String CONSTANTS = "the constant's ";
    private static final String THROWN = "thrown ";
    private static final String ANSWERED = "answered ";

    /**
     * A read's refusal as the exception or a caller's function carries it: a reason and its index, or a constraint
     * with its count and its bound.
     */
    record Refused(Reason reason, int index, Constraint constraint, long count, long bound) {

        static Refused of(JsonPointerParserException e) {
            return switch (e) {
                case JsonPointerSyntaxException syntax -> new Refused(syntax.reason(), syntax.index(), null, 0, 0);
                case JsonPointerConstraintException length -> new Refused(null, 0, length.constraint(), length.count(),
                        length.bound());
            };
        }
    }

    /** What a told refusal throws, carrying what it was told: the refusal, the text, its range and the format. */
    static final class Told extends RuntimeException {

        final Refused refused;
        final CharSequence text;
        final int from;
        final int to;
        final JsonPointerFormat format;

        Told(Refused refused, CharSequence text, int from, int to, JsonPointerFormat format) {
            super(null, null, false, false);
            this.refused = refused;
            this.text = text;
            this.from = from;
            this.to = to;
            this.format = format;
        }
    }

    /** The format of {@code builder}'s options whose read refusals are a caller's, each a {@link Told}. */
    static JsonPointerFormat telling(JsonPointerFormat.Builder builder) {
        return builder.readRefusal(TELLING).build();
    }

    private static final ReadRefusal TELLING = new ReadRefusal() {

        @Override
        public RuntimeException syntax(CharSequence text, int from, int to, JsonPointerFormat format, Reason reason,
                int index) {
            return new Told(new Refused(reason, index, null, 0, 0), text, from, to, format);
        }

        @Override
        public RuntimeException length(CharSequence text, int from, int to, JsonPointerFormat format,
                Constraint constraint, long count, long bound) {
            return new Told(new Refused(null, 0, constraint, count, bound), text, from, to, format);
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
                Constraint constraint, long count, long bound) {
            throw new AssertionError("the refusal was called");
        }
    };

    /** The format of the case's form and options, but those {@code left} names. */
    private static JsonPointerFormat.Builder options(boolean fragment, Case c, Set<String> left) {
        JsonPointerFormat.Builder builder = JsonPointerFormat.builder().form(fragment ? Form.FRAGMENT : Form.TEXT);
        if (c.option("max_length") != null && !left.contains("max_length")) {
            builder.maxLength(HubSuite.longValue(c.option("max_length")));
        }
        if (c.option("min_length") != null && !left.contains("min_length")) {
            builder.minLength(HubSuite.longValue(c.option("min_length")));
        }
        return builder;
    }

    private static JsonPointerFormat.Builder options(boolean fragment, Case c) {
        return options(fragment, c, Set.of());
    }

    @TestFactory
    List<DynamicTest> everyCaseOfTheHubsSuiteHolds() {
        return tests(HubSuite.casesDirectory(), COUNTS, COUNTED, OUT_OF_BOUNDS, ASKED, HubVectorsTest::judge);
    }

    /**
     * The suite's tests, of the suite in {@code cases}, each case judged by {@code judge}, and a last test holding the
     * runner's tallies over the suite to the figures given: the cases judged with the reader's own faults to the cases
     * run, the cases whose count was compared to {@code counted}, and the spellings out of bounds met to
     * {@code outOfBounds}. The reader's own tests give it a planted suite and a judge of their own.
     */
    static List<DynamicTest> tests(Path cases, Counts counts, int counted, int outOfBounds, Judge judge) {
        return tests(cases, counts, counted, outOfBounds, null, judge);
    }

    /**
     * {@link #tests}, holding the count of each of the format's entry points asked over the suite to {@code asked}
     * where it is given: every one asked, and none less or more often than the suite at the pin asks it.
     */
    static List<DynamicTest> tests(Path cases, Counts counts, int counted, int outOfBounds, Map<String, Integer> asked,
                                   Judge judge) {
        HubWrites.beginSuite();
        Entries.reset();
        List<DynamicTest> tests = new ArrayList<>(HubSuite.tests(cases, HUB, FORMATS, c -> List.of(), Set.of(),
                counts, judge));
        tests.add(DynamicTest.dynamicTest("the README's writer's reasons and writer's options", () -> {
            List<String> faults = writers(Files.readString(cases.resolve("README.md"), StandardCharsets.UTF_8), FORMATS);
            assertEquals(List.of(), faults, String.join("\n", faults));
        }));
        if (asked != null) {
            tests.add(DynamicTest.dynamicTest("the entry points asked", () -> asked(asked)));
        }
        tests.add(DynamicTest.dynamicTest("the reader's own tallies", () -> {
            assertEquals(counts.run(), HubWrites.judgedSince(),
                    "fault of the reader: the cases judged with the reader's own faults, against the cases run");
            assertEquals(counted, HubWrites.comparedSince(),
                    "fault of the reader: the cases whose count was compared, against the suite's at the pin");
            assertEquals(outOfBounds, HubWrites.outOfBoundsSince(),
                    "fault of the reader: the spellings out of bounds met, against the suite's at the pin");
        }));
        return tests;
    }

    /**
     * Holds the count of each entry point asked since the suite began to {@code expected}, where it is given: every
     * one of the format's is asked, and each as often as the suite at the pin asks it.
     */
    static void asked(Map<String, Integer> expected) {
        assertEquals(new TreeMap<>(expected), new TreeMap<>(Entries.counted()), "fault of the reader: the count of"
                + " each entry point asked over the suite, against the suite's at the pin");
        assertEquals(Set.copyOf(Entries.NAMES), Entries.bases(expected.keySet()),
                "fault of the reader: an entry point never asked");
    }

    private static final Pattern ROW = Pattern.compile("\\| `([A-Za-z0-9_]+)` \\| ([^|]*) \\|.*");
    private static final Pattern QUOTED = Pattern.compile("`([a-z0-9-]+)`");

    /**
     * Where the README's tables under {@code ## The writer's reasons} and {@code ## The writer's options} part from the
     * reader's {@code formats}. Each row names a reason or an option in backquotes, then the formats it is of, each in
     * backquotes. A writer's reason is one that the README lists, and nothing else makes one, so a reason the reader
     * declares of a format and the README does not, or the other way, is a fault; and so for an option.
     */
    static List<String> writers(String readme, Map<String, Format> formats) {
        List<String> faults = new ArrayList<>();
        for (boolean reasons : new boolean[] {true, false}) {
            String heading = reasons ? "The writer's reasons" : "The writer's options";
            int from = readme.indexOf("\n## " + heading + "\n");
            if (from < 0) {
                faults.add("fault of the suite: its README has no section " + heading);
                continue;
            }
            int to = readme.indexOf("\n## ", from + 1);
            Map<String, Set<String>> listed = new TreeMap<>();
            formats.keySet().forEach(format -> listed.put(format, new TreeSet<>()));
            for (String line : readme.substring(from, to < 0 ? readme.length() : to).lines().toList()) {
                Matcher row = ROW.matcher(line);
                if (row.matches()) {
                    for (Matcher of = QUOTED.matcher(row.group(2)); of.find(); ) {
                        listed.computeIfAbsent(of.group(1), format -> new TreeSet<>()).add(row.group(1));
                    }
                }
            }
            listed.forEach((name, named) -> {
                Format format = formats.get(name);
                Set<String> declared = format == null ? Set.of()
                        : new TreeSet<>(reasons ? format.writerReasons() : format.writerOptions());
                if (format == null || !declared.equals(named)) {
                    faults.add("fault of the suite or of the reader: the README's " + heading + " of " + name + " are "
                            + named + ", and the reader's " + declared);
                }
            });
        }
        return faults;
    }

    /** A case's judgement, held to the reader's own faults. */
    static List<String> judge(Case c) {
        return judge(c, () -> judgeCase(c));
    }

    /**
     * {@code judgement} of {@code c}, held to every entry point and question the port has for the case, and to how
     * often its shape asks each of the format's entry points.
     */
    static List<String> judge(Case c, Supplier<List<String>> judgement) {
        List<String> required = required(c);
        return HubWrites.judged(c, required, entries(required), judgement);
    }

    /** How often {@code required} asks each of the format's entry points, {@link Entries#NAMES}. */
    static Map<String, Integer> entries(List<String> required) {
        Map<String, Integer> entries = new TreeMap<>();
        for (String name : required) {
            String entry = entry(name);
            if (entry != null) {
                entries.merge(entry, 1, Integer::sum);
            }
        }
        return entries;
    }

    private static final Pattern QUESTION = Pattern.compile(
            "(?:the format's |the constant's )?(?:without (?:min|max)_length: )?(?:thrown |answered )?(.*)");

    /**
     * The entry point of the format that the question {@code name} asks, one of {@link Entries#NAMES}, or null of a
     * question of a value, which asks none.
     */
    static String entry(String name) {
        Matcher asked = QUESTION.matcher(name);
        if (!asked.matches()) {
            throw new IllegalStateException(name);
        }
        String base = asked.group(1);
        if (QUESTIONS.contains(base)) {
            return null;
        }
        String entry = ENTRIES.get(base);
        if (entry == null) {
            throw new IllegalStateException("fault of the reader: no entry point is named for " + name);
        }
        return entry;
    }

    /** The questions asked of no entry point of the format. */
    private static final Set<String> QUESTIONS = Set.of("JsonPointer.of(List) and child()",
            "tokens(), size() and token(i)", "parent()", "the pointer of no tokens", "fragment()", "fragmentOctets()",
            "text()", "toString()", "textOctets()", "the parent's text", "the parent's child", "build",
            "isArrayIndex(token)", "isArrayIndex(String, from, to)", "arrayIndex(token)", "arrayIndex(String, from, to)",
            "isAfterLast(token)", "isAfterLast(String, from, to)");

    /**
     * The entry point each question of the format asks, by the name {@link Entries} counts: the signature, and the
     * class of the text where the format's method takes a {@code CharSequence} first.
     */
    private static final Map<String, String> ENTRIES = entries();

    private static Map<String, String> entries() {
        Map<String, String> entries = new TreeMap<>();
        String pointer = "readJsonPointer(CharSequence)";
        String value = "readValue(CharSequence, JsonPointerValue)[String]";
        List.of("readJsonPointer(String)", "the pointer read, against JsonPointer.of(accepted)", "written read again")
                .forEach(name -> entries.put(name, pointer + "[String]"));
        entries.put("readJsonPointer(StringBuilder)", pointer + "[StringBuilder]");
        entries.put("readValue(text, fold)", value);
        entries.put("readValue(text, fold), told", value);
        entries.put("readValue(text, start, fold)", "readValue(CharSequence, Object, JsonPointerValue)[String]");
        entries.put("tryReadJsonPointer(String)", "tryReadJsonPointer(CharSequence)[String]");
        entries.put("isValid(String)", "isValid(CharSequence)[String]");
        entries.put("tryReadValue(text, fold)", "tryReadValue(CharSequence, JsonPointerValue)[String]");
        entries.put("tryReadValue(text, start, fold)", "tryReadValue(CharSequence, Object, JsonPointerValue)[String]");
        entries.put("readString(String)", "readString(CharSequence)[String]");
        entries.put("tryReadString(StringBuilder)", "tryReadString(CharSequence)[StringBuilder]");
        for (String kind : List.of("String", "recording")) {
            String host = kind.equals("String") ? "[String]" : "[Recording]";
            List<String> ranged = rangedReads(kind);
            List<String> to = List.of("readJsonPointer(CharSequence, int, int)", "readString(CharSequence, int, int)",
                    "readValue(CharSequence, int, int, JsonPointerValue)",
                    "readValue(CharSequence, int, int, Object, JsonPointerValue)",
                    "tryReadJsonPointer(CharSequence, int, int)", "isValid(CharSequence, int, int)",
                    "tryReadString(CharSequence, int, int)", "tryReadValue(CharSequence, int, int, JsonPointerValue)",
                    "tryReadValue(CharSequence, int, int, Object, JsonPointerValue)",
                    "readValue(CharSequence, int, int, Object, JsonPointerValue)",
                    "readJsonPointer(CharSequence, int, int)");
            for (int i = 0; i < ranged.size(); i++) {
                entries.put(ranged.get(i), to.get(i) + host);
            }
        }
        for (String kind : List.of("UTF-8", "octets")) {
            List<String> octets = octetReads(kind);
            List<String> to = List.of("readJsonPointer(byte[], int, int)", "readJsonPointer(byte[], int, int)",
                    "readValue(byte[], int, int, JsonPointerValue)",
                    "readValue(byte[], int, int, Object, JsonPointerValue)", "readString(byte[], int, int)",
                    "tryReadJsonPointer(byte[], int, int)", "isValid(byte[], int, int)", "tryReadString(byte[], int, int)",
                    "tryReadValue(byte[], int, int, JsonPointerValue)",
                    "tryReadValue(byte[], int, int, Object, JsonPointerValue)",
                    "readValue(byte[], int, int, JsonPointerValue)",
                    "readValue(byte[], int, int, Object, JsonPointerValue)");
            for (int i = 0; i < octets.size(); i++) {
                entries.put(octets.get(i), to.get(i));
            }
        }
        List.of("write(StringBuilder, JsonPointer)", "write(byte[], int, JsonPointer)", "isWritable(JsonPointer)",
                "write(StringBuilder, List)", "isWritable(List)", "write(StringBuilder, String)",
                "isWritable(CharSequence)").forEach(name -> entries.put(name, name));
        entries.put("isWritable(CharSequence)", "isWritable(CharSequence)[String]");
        return Map.copyOf(entries);
    }

    static List<String> judgeCase(Case c) {
        List<String> differences = new ArrayList<>();
        HubWrites.whose("");
        if (c.format().equals("array-index")) {
            arrayIndex(c, differences);
            return differences;
        }
        boolean fragment = c.format().equals("fragment");
        if (c.refused() != null && c.refused().options()) {
            String built;
            try {
                options(fragment, c).build();
                built = "built";
            } catch (IllegalArgumentException e) {
                built = "refused";
            }
            same("build", "refused", built, differences);
            return differences;
        }
        JsonPointerFormat constant = fragment ? JsonPointerFormat.FRAGMENT : JsonPointerFormat.STANDARD;
        if (c.value() != null) {
            value(c, fragment, FORMATS_OWN, options(fragment, c).build(), differences);
            if (c.options() == null) {
                value(c, fragment, CONSTANTS, constant, differences);
            }
            return differences;
        }
        read(c, fragment, FORMATS_OWN, options(fragment, c).build(), true, differences);
        if (c.options() == null) {
            read(c, fragment, CONSTANTS, constant, false, differences);
        }
        return differences;
    }

    // ---- What the runner asks of each case, which it is held to ----

    /** The reads of a whole text, of a {@code String} or a {@code StringBuilder}. */
    private static final List<String> WHOLE_READS = List.of("readJsonPointer(String)",
            "readJsonPointer(StringBuilder)", "readValue(text, fold)", "readValue(text, start, fold)",
            "tryReadJsonPointer(String)", "isValid(String)", "tryReadValue(text, fold)",
            "tryReadValue(text, start, fold)", "readValue(text, fold), told", "readString(String)",
            "tryReadString(StringBuilder)");

    /**
     * The reads of a range of a larger text of {@code kind}: a {@code String}, or a {@link Recording} of it, which
     * the library reads as any {@code CharSequence} and not by the fast path of a {@code String}.
     */
    private static List<String> rangedReads(String kind) {
        return List.of("readJsonPointer(" + kind + ", from, to)", "readString(" + kind + ", from, to)",
                "readValue(" + kind + ", from, to, fold)", "readValue(" + kind + ", from, to, start, fold)",
                "tryReadJsonPointer(" + kind + ", from, to)", "isValid(" + kind + ", from, to)",
                "tryReadString(" + kind + ", from, to)", "tryReadValue(" + kind + ", from, to, fold)",
                "tryReadValue(" + kind + ", from, to, start, fold)", "readValue(" + kind + ", from, to, start, fold), told",
                "readJsonPointer(" + kind + ", from, to), told");
    }

    /** Every read of a text, whole and of a range of a {@code String} and of a {@link Recording}. */
    private static final List<String> TEXT_READS = Stream.of(WHOLE_READS, rangedReads("String"),
            rangedReads("recording")).flatMap(List::stream).toList();

    private static List<String> octetReads(String kind) {
        return List.of("readJsonPointer(byte[] " + kind + ", 0, length)", "readJsonPointer(byte[] " + kind
                        + ", from, to)", "readValue(byte[] " + kind + ", from, to, fold)",
                "readValue(byte[] " + kind + ", from, to, start, fold)", "readString(byte[] " + kind + ", from, to)",
                "tryReadJsonPointer(byte[] " + kind + ")", "isValid(byte[] " + kind + ")",
                "tryReadString(byte[] " + kind + ")", "tryReadValue(byte[] " + kind + ", from, to, fold)",
                "tryReadValue(byte[] " + kind + ", from, to, start, fold)",
                "readValue(byte[] " + kind + ", from, to, fold), told",
                "readValue(byte[] " + kind + ", from, to, start, fold), told");
    }

    private static final List<String> POINTER_WRITES = List.of("write(StringBuilder, JsonPointer)",
            "write(byte[], int, JsonPointer)", "isWritable(JsonPointer)");
    private static final List<String> TOKEN_WRITES = List.of("write(StringBuilder, List)", "isWritable(List)");
    private static final List<String> TEXT_WRITES = List.of("write(StringBuilder, String)", "isWritable(CharSequence)");

    /** Each of {@code names} under {@code whose}, through the library's refusal and through a caller's. */
    private static List<String> moded(String whose, List<String> names) {
        List<String> out = new ArrayList<>();
        for (String mode : List.of(THROWN, ANSWERED)) {
            names.forEach(name -> out.add(whose + mode + name));
        }
        return out;
    }

    /** The questions {@link #made} asks of the pointer of {@code tokens}. */
    private static List<String> made(List<String> tokens) {
        return tokens.isEmpty() ? List.of("JsonPointer.of(List) and child()", "tokens(), size() and token(i)")
                : List.of("JsonPointer.of(List) and child()", "tokens(), size() and token(i)", "parent()");
    }

    /**
     * The entry points the port has for the case, every one of which the runner must ask: of each format the case is
     * asked of, every read of its text or octets, the write of its text, every write of its value, read or given,
     * and every question of a value.
     */
    static List<String> required(Case c) {
        if (c.format().equals("array-index")) {
            return List.of("isArrayIndex(token)", "isArrayIndex(String, from, to)", "arrayIndex(token)",
                    "arrayIndex(String, from, to)", "isAfterLast(token)", "isAfterLast(String, from, to)");
        }
        if (c.refused() != null && c.refused().options()) {
            return List.of("build");
        }
        List<String> required = new ArrayList<>();
        for (String whose : c.options() == null ? List.of(FORMATS_OWN, CONSTANTS) : List.of(FORMATS_OWN)) {
            if (c.value() != null) {
                List<String> tokens = strings(c.value());
                required.addAll(moded(whose, TOKEN_WRITES));
                if (spell(tokens, false) != null) {
                    required.addAll(moded(whose, POINTER_WRITES));
                    required.addAll(moded(whose, TEXT_WRITES));
                    made(tokens).forEach(name -> required.add(whose + name));
                }
                continue;
            }
            if (c.input() == null) {
                octetReads("octets").forEach(name -> required.add(whose + name));
                continue;
            }
            TEXT_READS.forEach(name -> required.add(whose + name));
            if (!lone(c.input())) {
                octetReads("UTF-8").forEach(name -> required.add(whose + name));
            }
            required.addAll(moded(whose, TEXT_WRITES));
            if (c.accepted() != null) {
                List<String> tokens = strings(c.accepted());
                List<String> questions = new ArrayList<>(made(tokens));
                questions.addAll(List.of("the pointer read, against JsonPointer.of(accepted)", "written read again",
                        "the pointer of no tokens"));
                questions.addAll(c.format().equals("fragment") ? List.of("fragment()", "fragmentOctets()")
                        : List.of("text()", "toString()", "textOctets()"));
                if (!tokens.isEmpty()) {
                    questions.addAll(List.of("the parent's text", "the parent's child"));
                }
                questions.forEach(name -> required.add(whose + name));
                required.addAll(moded(whose, POINTER_WRITES));
                required.addAll(moded(whose, TOKEN_WRITES));
                String broken = outOfBounds(c);
                if (broken != null && c.option(broken) != null) {
                    required.addAll(moded(whose + "without " + broken + ": ", POINTER_WRITES));
                    required.addAll(moded(whose + "without " + broken + ": ", TOKEN_WRITES));
                }
            }
        }
        return required;
    }

    // ---- A text read ----

    /**
     * Every read of the case's text by {@code format}, and what is written of it, each difference and each entry point
     * asked under {@code whose} name. {@code own} is whether the format is the one of the case's options, which a
     * spelling out of bounds is judged by.
     */
    private static void read(Case c, boolean fragment, String whose, JsonPointerFormat format, boolean own,
                             List<String> every) {
        HubWrites.whose(whose);
        List<String> differences = new ArrayList<>();
        List<Read> reads = new ArrayList<>();
        JsonPointerFormat telling = telling(options(fragment, c));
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
        if (c.accepted() != null && c.input() != null) {
            List<String> tokens = strings(c.accepted());
            made(tokens, differences);
            JsonPointer read = Entries.readJsonPointer(format, c.input());
            same("the pointer read, against JsonPointer.of(accepted)", JsonPointer.of(tokens), read, differences);
            readValue(c, fragment, format, own, read, differences);
            own(fragment, read, c.written(), differences);
            derived(fragment, read, c.written(), differences);
            JsonPointerFormat again = options(fragment, c, Set.of("min_length")).build();
            same("written read again", read, Entries.readJsonPointer(again, c.written()), differences);
        }
        differences.forEach(difference -> every.add(whose + difference));
    }

    /**
     * The length of its own that {@code written} breaks, of the case's options or their defaults, or null: where
     * there is one the case is the contract's spelling out of bounds, since the read kept that length.
     */
    static String outOfBounds(Case c) {
        long length = HubWrites.codePoints(c.written());
        if (length < HubWrites.figure(c.format(), c.options(), "min_length")) {
            return "min_length";
        }
        return length > HubWrites.figure(c.format(), c.options(), "max_length") ? "max_length" : null;
    }

    /**
     * Every write of the pointer read, by the format of the case's options: {@code written}, or, of a spelling out of
     * bounds, the refusal for the length it breaks with the code points of {@code written} as its count; then, where
     * the case sets that length, {@code written} by the format of its other options.
     */
    private static void readValue(Case c, boolean fragment, JsonPointerFormat format, boolean own, JsonPointer read,
                                  List<String> differences) {
        String broken = outOfBounds(c);
        Answer expected = Answer.written(c.written());
        if (broken != null) {
            if (own) {
                HubWrites.outOfBounds();
            }
            expected = Answer.refused(HubWrites.Kind.CONSTRAINT, broken.toUpperCase(Locale.ROOT), null,
                    HubWrites.codePoints(c.written()), null).bounded(c.format(), c.options());
        }
        writes("", format, read, read.tokens(), null, c.written(), expected, differences);
        if (broken != null && c.option(broken) != null) {
            writes("without " + broken + ": ", options(fragment, c, Set.of(broken)).build(), read, read.tokens(), null,
                    c.written(), Answer.written(c.written()), differences);
        }
    }

    /**
     * The value's own text, which a pointer gives of itself held to no length, compared with {@code written}: its text
     * or its fragment, and the count of its octets. It is no write the suite asks, and is asked of a value read alone.
     */
    private static void own(boolean fragment, JsonPointer pointer, String written, List<String> differences) {
        if (fragment) {
            same("fragment()", written, pointer.fragment(), differences);
            same("fragmentOctets()", written.length(), pointer.fragmentOctets(), differences);
        } else {
            same("text()", written, pointer.text(), differences);
            same("toString()", written, pointer.toString(), differences);
            same("textOctets()", written.getBytes(StandardCharsets.UTF_8).length, pointer.textOctets(), differences);
        }
    }

    /**
     * The text as given: read as itself, and written as itself, or refused by the write as the read refuses it, with
     * the same reason and index or the same constraint, count and bound.
     */
    private static void given(Case c, JsonPointerFormat format, List<String> differences) {
        String text = c.input();
        new Read("readString(String)", text, 0, false, () -> {
            String read = Entries.readString(format, text);
            return List.of(read == text ? read : "a copy of the String it was given");
        }, List.of(text)).judge(c, differences);
        tried("tryReadString(StringBuilder)", c, List.of(text),
                () -> Entries.tryReadString(format, new StringBuilder(text)).map(List::of), differences);
        Answer expected = c.accepted() != null ? Answer.written(text)
                : HubWrites.expected(c.refused(), WRITER_REASONS, c.refused().index() == null ? null
                        : Case.utf16(text, c.refused().index())).bounded(c.format(), c.options());
        writes("", format, expected, differences, (mode, f, j) -> {
            j.write(mode + "write(StringBuilder, String)", sink -> Entries.write(f, sink, text));
            j.handed(mode + "write(StringBuilder, String)", text);
            j.check(mode + "isWritable(CharSequence)", Entries.isWritable(f, text));
        });
    }

    /**
     * The text as a {@code String} and a {@code StringBuilder}, whole; and over a range of a larger text, of a
     * {@code String} and again of a {@link Recording} of it, which holds each read of a range to the range.
     */
    private static void text(Case c, boolean fragment, JsonPointerFormat format, JsonPointerFormat telling,
                             List<Read> reads, List<String> differences) {
        String text = c.input();
        String before = fragment ? BEFORE_FRAGMENT : BEFORE_TEXT;
        String buffer = before + text + (fragment ? AFTER_FRAGMENT : AFTER_TEXT);
        int from = before.length();
        int to = from + text.length();
        reads.add(new Read("readJsonPointer(String)", text, 0, false,
                () -> Entries.readJsonPointer(format, text).tokens()));
        reads.add(new Read("readJsonPointer(StringBuilder)", text, 0, false,
                () -> Entries.readJsonPointer(format, new StringBuilder(text)).tokens()));
        reads.add(new Read("readValue(text, fold)", text, 0, false,
                () -> Entries.readValue(format, text, collect(null, buffer))));
        reads.add(new Read("readValue(text, start, fold)", text, 0, false,
                () -> Entries.readValue(format, text, start(), collect(null, buffer)), started(c)));
        present("tryReadJsonPointer(String)", Entries.tryReadJsonPointer(format, text), c, differences);
        verdict("isValid(String)", Entries.isValid(format, text), c, differences);
        tried("tryReadValue(text, fold)", c, () -> Entries.tryReadValue(refused(format), text, collect(null, buffer)),
                differences);
        tried("tryReadValue(text, start, fold)", c, started(c),
                () -> Entries.tryReadValue(refused(format), text, start(), collect(null, buffer)), differences);
        functions("readValue(text, fold), told", c, text, 0, 0, text.length(), false, text, telling, null,
                calls -> Entries.readValue(telling, text, collect(calls, buffer)), differences);
        ranged(c, format, telling, text, from, to, "String", name -> buffer, reads, differences);
        Map<String, Recording> recordings = new LinkedHashMap<>();
        rangedReads("recording").forEach(name -> recordings.put(name, new Recording(buffer)));
        List<Read> recorded = new ArrayList<>();
        ranged(c, format, telling, text, from, to, "recording", recordings::get, recorded, differences);
        recorded.forEach(read -> read.judge(c, differences));
        boolean idle = c.refused() != null && c.refused().constraint() != null;
        recordings.forEach((name, recording) -> recording.judge(name, from, to, idle, differences));
    }

    /**
     * Every read of the range {@code [from, to)} of a larger text that holds {@code text} there, each of the text
     * {@code buffer} gives for its name. A fold is told that it must never be handed the whole text, which a read of
     * the range is never given.
     */
    private static void ranged(Case c, JsonPointerFormat format, JsonPointerFormat telling, String text, int from,
                               int to, String kind, Function<String, CharSequence> buffer, List<Read> reads,
                               List<String> differences) {
        String read = "readJsonPointer(" + kind + ", from, to)";
        reads.add(new Read(read, text, from, false,
                () -> Entries.readJsonPointer(format, buffer.apply(read), from, to).tokens()));
        String string = "readString(" + kind + ", from, to)";
        reads.add(new Read(string, text, from, false,
                () -> List.of(Entries.readString(format, buffer.apply(string), from, to)), List.of(text)));
        String value = "readValue(" + kind + ", from, to, fold)";
        reads.add(new Read(value, text, from, false,
                () -> Entries.readValue(format, buffer.apply(value), from, to, collect(null, text))));
        String started = "readValue(" + kind + ", from, to, start, fold)";
        reads.add(new Read(started, text, from, false,
                () -> Entries.readValue(format, buffer.apply(started), from, to, start(), collect(null, text)),
                started(c)));
        String tryRead = "tryReadJsonPointer(" + kind + ", from, to)";
        present(tryRead, Entries.tryReadJsonPointer(format, buffer.apply(tryRead), from, to), c, differences);
        String valid = "isValid(" + kind + ", from, to)";
        verdict(valid, Entries.isValid(format, buffer.apply(valid), from, to), c, differences);
        String tryString = "tryReadString(" + kind + ", from, to)";
        tried(tryString, c, List.of(text),
                () -> Entries.tryReadString(format, buffer.apply(tryString), from, to).map(List::of), differences);
        String tryValue = "tryReadValue(" + kind + ", from, to, fold)";
        tried(tryValue, c,
                () -> Entries.tryReadValue(refused(format), buffer.apply(tryValue), from, to, collect(null, text)),
                differences);
        String tryStarted = "tryReadValue(" + kind + ", from, to, start, fold)";
        tried(tryStarted, c, started(c), () -> Entries.tryReadValue(refused(format), buffer.apply(tryStarted), from, to,
                start(), collect(null, text)), differences);
        String toldStarted = "readValue(" + kind + ", from, to, start, fold), told";
        CharSequence startedGiven = buffer.apply(toldStarted);
        functions(toldStarted, c, text, from, from, to, false, startedGiven, telling, started(c),
                calls -> Entries.readValue(telling, startedGiven, from, to, start(), collect(calls, text)), differences);
        String toldRead = "readJsonPointer(" + kind + ", from, to), told";
        CharSequence readGiven = buffer.apply(toldRead);
        functions(toldRead, c, text, from, from, to, false, readGiven, telling, null,
                calls -> Entries.readJsonPointer(telling, readGiven, from, to).tokens(), differences);
    }

    /** A token a fold's start holds, which a read given that start folds the case's tokens after. */
    static final String START = "(the start)";

    /** A start for a read, holding {@link #START}. */
    private static List<String> start() {
        return new ArrayList<>(List.of(START));
    }

    /** The tokens a read from {@link #start} folds: {@link #START}, then the case's; null for a case refused. */
    static List<String> started(Case c) {
        if (c.accepted() == null) {
            return null;
        }
        List<String> tokens = new ArrayList<>(List.of(START));
        tokens.addAll(strings(c.accepted()));
        return tokens;
    }

    /**
     * A caller's buffer that notes the characters of it read, by {@code charAt}, {@code getChars},
     * {@code subSequence} or {@code toString}. A read of a range of it that read none of the range was asked of
     * another text, and one that read outside the range read what it was not given.
     */
    static final class Recording implements CharSequence {
        private final String text;
        int low = Integer.MAX_VALUE;
        int high = -1;

        Recording(String text) {
            this.text = text;
        }

        private void touch(int from, int to) {
            if (to > from) {
                low = Math.min(low, from);
                high = Math.max(high, to - 1);
            }
        }

        @Override
        public int length() {
            return text.length();
        }

        @Override
        public char charAt(int index) {
            touch(index, index + 1);
            return text.charAt(index);
        }

        /** {@code CharSequence.getChars} from JDK 25, which a builder's append may call. */
        public void getChars(int from, int to, char[] into, int at) {
            touch(from, to);
            text.getChars(from, to, into, at);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            touch(start, end);
            return text.substring(start, end);
        }

        @Override
        public String toString() {
            touch(0, text.length());
            return text;
        }

        /**
         * What is wrong of a read named {@code name} of the range {@code [from, to)} of this buffer, as it read it.
         * {@code idle} is whether reading nothing is right: of a text refused for its length, which is judged before
         * anything else of it, and of a long one from its length in units alone.
         */
        void judge(String name, int from, int to, boolean idle, List<String> differences) {
            if (high >= 0 && (low < from || high >= to)) {
                differences.add(name + " read the buffer from " + low + " to " + high + ", outside its range [" + from
                        + ", " + to + ")");
            } else if (high < 0 && to > from && !idle) {
                differences.add("fault of the reader: " + name + " never read the buffer it was given");
            }
        }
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
        // A fragment's octets are its characters, one an octet, as the format reads them to its text.
        String decoded = text != null ? text
                : new String(octets, fragment ? StandardCharsets.ISO_8859_1 : StandardCharsets.UTF_8);
        reads.add(new Read("readJsonPointer(byte[] " + kind + ", 0, length)", text, 0, true,
                () -> Entries.readJsonPointer(format, octets, 0, octets.length).tokens()));
        reads.add(new Read("readJsonPointer(byte[] " + kind + ", from, to)", text, from, true,
                () -> Entries.readJsonPointer(format, buffer, from, to).tokens()));
        reads.add(new Read("readValue(byte[] " + kind + ", from, to, fold)", text, from, true,
                () -> Entries.readValue(format, buffer, from, to, collect(null, null))));
        reads.add(new Read("readValue(byte[] " + kind + ", from, to, start, fold)", text, from, true,
                () -> Entries.readValue(format, buffer, from, to, start(), collect(null, null)), started(c)));
        reads.add(new Read("readString(byte[] " + kind + ", from, to)", text, from, true,
                () -> List.of(Entries.readString(format, buffer, from, to)), List.of(decoded)));
        present("tryReadJsonPointer(byte[] " + kind + ")", Entries.tryReadJsonPointer(format, buffer, from, to), c,
                differences);
        verdict("isValid(byte[] " + kind + ")", Entries.isValid(format, buffer, from, to), c, differences);
        tried("tryReadString(byte[] " + kind + ")", c, List.of(decoded),
                () -> Entries.tryReadString(format, buffer, from, to).map(List::of), differences);
        tried("tryReadValue(byte[] " + kind + ", from, to, fold)", c,
                () -> Entries.tryReadValue(refused(format), buffer, from, to, collect(null, null)), differences);
        tried("tryReadValue(byte[] " + kind + ", from, to, start, fold)", c, started(c),
                () -> Entries.tryReadValue(refused(format), buffer, from, to, start(), collect(null, null)), differences);
        functions("readValue(byte[] " + kind + ", from, to, fold), told", c, text, from, from, to, true, buffer,
                telling, null, calls -> Entries.readValue(telling, buffer, from, to, collect(calls, null)), differences);
        functions("readValue(byte[] " + kind + ", from, to, start, fold), told", c, text, from, from, to, true, buffer,
                telling, started(c), calls -> Entries.readValue(telling, buffer, from, to, start(), collect(calls, null)),
                differences);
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

    /** What a fold collects where it is handed the text it must never be handed. */
    static final String HANDED_OTHER = "(a token of another text than the one read)";

    /**
     * A fold that collects the tokens it is handed, from a list of its own where a read is given none, counting its
     * calls where {@code calls} is given. The library hands a fold the caller's own sequence where a token needs no
     * decoding, so a fold handed {@code never}, the whole text where a range of a larger one is read or the larger
     * one where the whole text is, collects {@link #HANDED_OTHER} too: the read was asked of another text.
     */
    static JsonPointerValue<List<String>> collect(int[] calls, CharSequence never) {
        return JsonPointerValue.of(ArrayList::new, (tokens, token, from, to) -> {
            if (calls != null) {
                calls[0]++;
            }
            if (never != null && token == never) {
                tokens.add(HANDED_OTHER);
            }
            tokens.add(token.subSequence(from, to).toString());
            return tokens;
        });
    }

    /** A try read of a fold: the tokens, or empty. */
    static void tried(String name, Case c, Supplier<Optional<List<String>>> call, List<String> differences) {
        tried(name, c, null, call, differences);
    }

    /** A try read, of what {@code wanted} holds, or of the case's tokens where it is null; or empty. */
    static void tried(String name, Case c, List<String> wanted, Supplier<Optional<List<String>>> call,
                      List<String> differences) {
        HubWrites.ask(name);
        Optional<List<String>> read;
        try {
            read = call.get();
        } catch (AssertionError e) {
            differences.add(name + " called the format's refusal");
            return;
        }
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().equals(wanted != null ? wanted : strings(c.accepted()))) {
            differences.add(name + " read " + show(read.get()) + ", expected " + expected(c));
        }
    }

    /** One raising entry point, whose index is turned to the case's unit as {@link #answered} says. */
    record Read(String name, String text, int offset, boolean octets, Supplier<List<String>> call,
                List<String> expected) {

        Read(String name, String text, int offset, boolean octets, Supplier<List<String>> call) {
            this(name, text, offset, octets, call, null);
        }

        void judge(Case c, List<String> differences) {
            HubWrites.ask(name);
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

    /**
     * The refusal worded for a report where it is not the case's, else null. A read of characters is held to the case's
     * code-point index; a read of octets to the octet index of it, which for a case of {@code octets} is the case's. A
     * refusal for a length is held to the case's constraint and count, and to the bound the case's options or the
     * default give it.
     */
    static String answered(Case c, String text, int offset, boolean octets, Refused refused) {
        HubSuite.Refusal expected = c.refused();
        if (refused.constraint() != null) {
            String constraint = refused.constraint().name().toLowerCase(Locale.ROOT);
            boolean same = expected != null && constraint.equals(expected.constraint())
                    && !HubWrites.differs(expected.count(), refused.count())
                    && refused.bound() == HubWrites.figure(c.format(), c.options(), constraint);
            return same ? null : constraint + " of the count " + refused.count() + " and the bound " + refused.bound();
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
    static void functions(String name, Case c, String text, int offset, int from, int to, boolean octets,
                          Object given, JsonPointerFormat format, List<String> wanted, Call call,
                          List<String> differences) {
        HubWrites.ask(name);
        int[] calls = new int[1];
        List<String> read;
        try {
            read = call.read(calls);
        } catch (Told told) {
            if (told.from != from || told.to != to) {
                differences.add(name + " handed its refusal the range [" + told.from + ", " + told.to + "), not ["
                        + from + ", " + to + ")");
            }
            if (told.format != format) {
                differences.add(name + " handed its refusal another format than the one that refused");
            }
            if (!handed(told.text, given)) {
                differences.add(name + " handed its refusal another text than the one it was given");
            }
            refused(name, c, text, offset, octets, told.refused, differences);
            if (calls[0] != 0) {
                differences.add(name + " folded " + calls[0] + " tokens of a text it refused");
            }
            return;
        }
        List<String> tokens = wanted != null ? wanted : c.accepted() == null ? null : strings(c.accepted());
        if (c.accepted() == null) {
            differences.add(name + " accepted " + show(read) + ", expected " + expected(c));
        } else if (!read.equals(tokens)) {
            differences.add(name + " read " + show(read) + ", expected " + show(tokens));
        }
    }

    /**
     * Whether a read's refusal was handed what the read was given: the very sequence, or, of octets, a view of the
     * whole array, each character the octet of its value.
     */
    static boolean handed(CharSequence text, Object given) {
        if (given instanceof byte[] octets) {
            if (text == null || text.length() != octets.length) {
                return false;
            }
            for (int i = 0; i < octets.length; i++) {
                if (text.charAt(i) != (octets[i] & 0xFF)) {
                    return false;
                }
            }
            return true;
        }
        return text == given;
    }

    @FunctionalInterface
    interface Call {
        List<String> read(int[] calls);
    }

    // ---- A value written ----

    /**
     * A {@code value} case, written through every write of {@code format}, the format of its options or the constant,
     * through the library's refusal and a caller's. A value whose token
     * holds a lone surrogate is no {@link JsonPointer}, whose making refuses it, and no text spells it: the README's
     * host type that holds less than the value, so it is asked of the write by tokens alone.
     */
    private static void value(Case c, boolean fragment, String whose, JsonPointerFormat format, List<String> every) {
        HubWrites.whose(whose);
        List<String> differences = new ArrayList<>();
        List<String> tokens = strings(c.value());
        String spelled = spell(tokens, fragment);
        Answer expected = c.written() != null ? Answer.written(c.written())
                : HubWrites.expected(c.refused(), WRITER_REASONS, null).bounded(c.format(), c.options());
        if (spelled != null) {
            made(tokens, differences);
        }
        JsonPointer pointer = spelled == null ? null : JsonPointer.of(tokens);
        writes("", format, pointer, tokens, spelled, spelled, expected, differences);
        differences.forEach(difference -> every.add(whose + difference));
    }

    /** One pass of writes of a format: its mode, the format and the judgement its answers are held to. */
    @FunctionalInterface
    private interface Pass {
        void ask(String mode, JsonPointerFormat format, Judged judged);
    }

    /**
     * {@code pass} through {@code format}, of the library's refusal, and through a format of its options with a
     * caller's refusal, each judged against {@code expected}, each entry point named after {@code label}.
     */
    private static void writes(String label, JsonPointerFormat format, Answer expected, List<String> differences,
                               Pass pass) {
        pass.ask(label + THROWN, format, new Judged(expected, differences));
        Answering answering = Answering.of(same(format));
        pass.ask(label + ANSWERED, answering.format, new Judged(expected, differences, answering));
    }

    /**
     * Every write of a value by {@code format}, through the library's refusal and a caller's: of {@code pointer},
     * where there is one, into a {@code StringBuilder} and into octets; of {@code tokens}; and of {@code text}, the
     * value's text in the form, where there is one; and the check of each. {@code spelled} sizes the octets.
     */
    private static void writes(String label, JsonPointerFormat format, JsonPointer pointer, List<String> tokens,
                               String text, String spelled, Answer expected, List<String> differences) {
        int size = HubWrites.AT + 4 + (spelled == null ? 0 : spelled.getBytes(StandardCharsets.UTF_8).length);
        writes(label, format, expected, differences, (mode, f, j) -> {
            if (pointer != null) {
                j.write(mode + "write(StringBuilder, JsonPointer)", sink -> Entries.write(f, sink, pointer));
                j.octets(mode + "write(byte[], int, JsonPointer)", size, into -> Entries.write(f, into, HubWrites.AT,
                        pointer));
                j.check(mode + "isWritable(JsonPointer)", Entries.isWritable(f, pointer));
            }
            HubWrites.Listed written = new HubWrites.Listed(tokens);
            j.write(mode + "write(StringBuilder, List)", sink -> Entries.write(f, sink, written));
            j.read(mode + "write(StringBuilder, List)", written);
            HubWrites.Listed checked = new HubWrites.Listed(tokens);
            j.check(mode + "isWritable(List)", Entries.isWritable(f, checked));
            j.read(mode + "isWritable(List)", checked);
            if (text != null) {
                j.write(mode + "write(StringBuilder, String)", sink -> Entries.write(f, sink, text));
                j.handed(mode + "write(StringBuilder, String)", text);
                j.check(mode + "isWritable(CharSequence)", Entries.isWritable(f, text));
            }
        });
    }

    /**
     * The reader's own spelling of {@code tokens}, as the README's The text and The fragment state it, or null where a
     * token holds a lone surrogate, which no text spells.
     */
    static String spell(List<String> tokens, boolean fragment) {
        StringBuilder text = new StringBuilder();
        for (String token : tokens) {
            if (lone(token)) {
                return null;
            }
            text.append('/').append(token.replace("~", "~0").replace("/", "~1"));
        }
        if (!fragment) {
            return text.toString();
        }
        StringBuilder out = new StringBuilder();
        for (byte b : text.toString().getBytes(StandardCharsets.UTF_8)) {
            int octet = b & 0xFF;
            if (octet < 0x80 && (Character.isLetterOrDigit(octet) || "-._~!$&'()*+,;=:@/?".indexOf(octet) >= 0)) {
                out.append((char) octet);
            } else {
                out.append('%').append(String.format("%02X", octet));
            }
        }
        return out.toString();
    }

    // ---- The questions of an accepted case ----

    /**
     * The README's questions of an accepted pointer whose text or fragment is {@code written}: its parent's is that text
     * up to its last {@code /}, which no token writes, and the parent's child with the last token is the pointer.
     */
    private static void derived(boolean fragment, JsonPointer pointer, String written, List<String> differences) {
        same("the pointer of no tokens", List.of("", "", "", JsonPointer.EMPTY), List.of(JsonPointer.EMPTY.text(),
                JsonPointer.EMPTY.fragment(), JsonPointer.of().text(), JsonPointer.of(List.of())), differences);
        List<String> tokens = pointer.tokens();
        if (tokens.isEmpty()) {
            return;
        }
        JsonPointer parent = pointer.parent();
        same("the parent's text", written.substring(0, written.lastIndexOf('/')),
                fragment ? parent.fragment() : parent.text(), differences);
        JsonPointer child = parent.child(tokens.getLast());
        same("the parent's child", List.of(pointer, pointer.text()), List.of(child, child.text()), differences);
    }

    /** The pointer of {@code tokens}, as each way of making one makes it, and what it answers of its tokens. */
    private static void made(List<String> tokens, List<String> differences) {
        JsonPointer of = JsonPointer.of(tokens.toArray(String[]::new));
        JsonPointer list = JsonPointer.of(tokens);
        JsonPointer built = built(tokens);
        same("JsonPointer.of(List) and child()", List.of(of, of, of.hashCode(), of.hashCode()),
                List.of(list, built, list.hashCode(), built.hashCode()), differences);
        List<String> each = new ArrayList<>();
        for (int i = 0; i < of.size(); i++) {
            each.add(of.token(i));
        }
        same("tokens(), size() and token(i)", List.of(tokens, tokens.size(), tokens),
                List.of(of.tokens(), of.size(), each), differences);
        if (!tokens.isEmpty()) {
            same("parent()", JsonPointer.of(tokens.subList(0, tokens.size() - 1)), of.parent(), differences);
        }
    }

    private static JsonPointer built(List<String> tokens) {
        JsonPointer pointer = JsonPointer.EMPTY;
        for (String token : tokens) {
            pointer = pointer.child(token);
        }
        return pointer;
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
        Map<String, Object[]> asked = new TreeMap<>();
        asked.put("isArrayIndex(token)", new Object[] {isIndex, JsonPointer.isArrayIndex(token)});
        asked.put("isArrayIndex(String, from, to)", new Object[] {isIndex, JsonPointer.isArrayIndex(buffer, from, to)});
        asked.put("arrayIndex(token)", new Object[] {value, JsonPointer.arrayIndex(token)});
        asked.put("arrayIndex(String, from, to)", new Object[] {value, JsonPointer.arrayIndex(buffer, from, to)});
        asked.put("isAfterLast(token)", new Object[] {afterLast, JsonPointer.isAfterLast(token)});
        asked.put("isAfterLast(String, from, to)", new Object[] {afterLast, JsonPointer.isAfterLast(buffer, from, to)});
        asked.forEach((name, pair) -> same(name, pair[0], pair[1], differences));
    }

    private static String expected(Case c) {
        return c.accepted() != null ? "the tokens " + show(strings(c.accepted())) : HubSuite.expected(c.refused());
    }

    static void present(String name, Optional<JsonPointer> read, Case c, List<String> differences) {
        HubWrites.ask(name);
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().tokens().equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read.get().tokens()) + ", expected " + expected(c));
        }
    }

    static void verdict(String name, boolean answered, Case c, List<String> differences) {
        HubWrites.ask(name);
        if (answered != (c.accepted() != null)) {
            differences.add(name + " answered " + answered + ", expected " + expected(c));
        }
    }

    /** A question asked of a value, told to the case's tally, and its answer compared. */
    static void same(String name, Object expected, Object answered, List<String> differences) {
        HubWrites.ask(name);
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
