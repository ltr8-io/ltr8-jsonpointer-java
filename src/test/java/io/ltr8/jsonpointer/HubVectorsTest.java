package io.ltr8.jsonpointer;

import io.ltr8.jsonpointer.JsonPointerConstraintException.Constraint;
import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import io.ltr8.vectors.HubSuite;
import io.ltr8.vectors.HubSuite.Case;
import io.ltr8.vectors.HubSuite.Counts;
import io.ltr8.vectors.HubSuite.Format;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * The hub's conformance suite ({@code ltr8-jsonpointer/conformance/cases/}), every case judged through each entry point
 * of a {@link JsonPointerParser} of the case's options and, where it sets none, of {@link JsonPointer}: the text and the
 * fragment, whole and over a range, as a {@code String} and as a {@code StringBuilder}, their octets over a range of a
 * {@code byte[]}, a parser reading with the caller's functions, from the fold's start and from one given, every
 * writer over the value read and over the value made from its tokens, the questions the hub's README asks of every
 * accepted case, and the array-index functions.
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

    /**
     * A refusal as the exception or a caller's function carries it: a reason and its index, or a constraint and its
     * figure.
     */
    private record Refused(Reason reason, int index, Constraint constraint, int bound) {
    }

    /** The reads of one form, a parser's or the ones {@link JsonPointer} names for it. */
    private interface Reads {
        JsonPointer parse(CharSequence text);
        JsonPointer parse(CharSequence text, int from, int to);
        JsonPointer parse(byte[] text, int from, int to);
        Optional<JsonPointer> tryParse(CharSequence text);
        Optional<JsonPointer> tryParse(CharSequence text, int from, int to);
        Optional<JsonPointer> tryParse(byte[] text, int from, int to);
        boolean isValid(CharSequence text);
        boolean isValid(CharSequence text, int from, int to);
        boolean isValid(byte[] text, int from, int to);
        /** The parser of the same form and options, reading with {@code value} and {@code refusal}. */
        <T> JsonPointerParser<T> reading(JsonPointerValue<T> value, JsonPointerRefusal<T> refusal);
    }

    private record ParserReads(JsonPointerParser.Builder<JsonPointer> options, JsonPointerParser<JsonPointer> parser)
            implements Reads {

        ParserReads(JsonPointerParser.Builder<JsonPointer> options) {
            this(options, options.build());
        }

        @Override
        public JsonPointer parse(CharSequence text) {
            return parser.parse(text);
        }

        @Override
        public JsonPointer parse(CharSequence text, int from, int to) {
            return parser.parse(text, from, to);
        }

        @Override
        public JsonPointer parse(byte[] text, int from, int to) {
            return parser.parse(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text) {
            return parser.tryParse(text);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text, int from, int to) {
            return parser.tryParse(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(byte[] text, int from, int to) {
            return parser.tryParse(text, from, to);
        }

        @Override
        public boolean isValid(CharSequence text) {
            return parser.isValid(text);
        }

        @Override
        public boolean isValid(CharSequence text, int from, int to) {
            return parser.isValid(text, from, to);
        }

        @Override
        public boolean isValid(byte[] text, int from, int to) {
            return parser.isValid(text, from, to);
        }

        @Override
        public <T> JsonPointerParser<T> reading(JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
            return options.reading(value, refusal).build();
        }
    }

    private static final class TextReads implements Reads {

        @Override
        public JsonPointer parse(CharSequence text) {
            return JsonPointer.parse(text);
        }

        @Override
        public JsonPointer parse(CharSequence text, int from, int to) {
            return JsonPointer.parse(text, from, to);
        }

        @Override
        public JsonPointer parse(byte[] text, int from, int to) {
            return JsonPointer.parse(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text) {
            return JsonPointer.tryParse(text);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text, int from, int to) {
            return JsonPointer.tryParse(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(byte[] text, int from, int to) {
            return JsonPointer.tryParse(text, from, to);
        }

        @Override
        public boolean isValid(CharSequence text) {
            return JsonPointer.isValid(text);
        }

        @Override
        public boolean isValid(CharSequence text, int from, int to) {
            return JsonPointer.isValid(text, from, to);
        }

        @Override
        public boolean isValid(byte[] text, int from, int to) {
            return JsonPointer.isValid(text, from, to);
        }

        @Override
        public <T> JsonPointerParser<T> reading(JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
            return JsonPointer.parser().reading(value, refusal).build();
        }
    }

    private static final class FragmentReads implements Reads {

        @Override
        public JsonPointer parse(CharSequence text) {
            return JsonPointer.parseFragment(text);
        }

        @Override
        public JsonPointer parse(CharSequence text, int from, int to) {
            return JsonPointer.parseFragment(text, from, to);
        }

        @Override
        public JsonPointer parse(byte[] text, int from, int to) {
            return JsonPointer.parseFragment(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text) {
            return JsonPointer.tryParseFragment(text);
        }

        @Override
        public Optional<JsonPointer> tryParse(CharSequence text, int from, int to) {
            return JsonPointer.tryParseFragment(text, from, to);
        }

        @Override
        public Optional<JsonPointer> tryParse(byte[] text, int from, int to) {
            return JsonPointer.tryParseFragment(text, from, to);
        }

        @Override
        public boolean isValid(CharSequence text) {
            return JsonPointer.isValidFragment(text);
        }

        @Override
        public boolean isValid(CharSequence text, int from, int to) {
            return JsonPointer.isValidFragment(text, from, to);
        }

        @Override
        public boolean isValid(byte[] text, int from, int to) {
            return JsonPointer.isValidFragment(text, from, to);
        }

        @Override
        public <T> JsonPointerParser<T> reading(JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
            return JsonPointer.fragmentParser().reading(value, refusal).build();
        }
    }

    /** The options of the case, {@code min_length} left out where {@code written} is read again. */
    private static JsonPointerParser.Builder<JsonPointer> options(boolean fragment, Case c, boolean least) {
        JsonPointerParser.Builder<JsonPointer> builder = fragment ? JsonPointer.fragmentParser() : JsonPointer.parser();
        if (c.option("max_length") != null) {
            builder.maxLength(HubSuite.integer(c.option("max_length")));
        }
        if (least && c.option("min_length") != null) {
            builder.minLength(HubSuite.integer(c.option("min_length")));
        }
        return builder;
    }

    /** What the suite at {@code SUITE_PIN} comes to: the cases asked, and none skipped. It changes with the pin. */
    private static final Counts COUNTS = new Counts(3903, Map.of());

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
                differences.add("the parser was built, and the case refuses its options");
            } catch (IllegalArgumentException e) {
                // Refused, which is the whole of what the case asks.
            }
            return differences;
        }
        if (c.value() != null) {
            List<String> tokens = strings(c.value());
            if (c.refused() != null) {
                refusedTokens(tokens, c, differences);
                return differences;
            }
            made(tokens, differences);
            // A value is written whatever the length of its text, which the greatest limit reads again.
            Reads again = new ParserReads(fragment ? JsonPointer.fragmentParser().maxLength(65_536)
                    : JsonPointer.parser().maxLength(8_192));
            for (JsonPointer pointer : List.of(JsonPointer.of(tokens.toArray(String[]::new)), JsonPointer.of(tokens),
                    built(tokens))) {
                written(fragment, again, pointer, c.written(), differences);
            }
            return differences;
        }
        read(c, fragment, "the parser's ", new ParserReads(options(fragment, c, true)),
                new ParserReads(options(fragment, c, false)), differences);
        if (c.options() == null) {
            Reads named = fragment ? new FragmentReads() : new TextReads();
            read(c, fragment, "JsonPointer's ", named, named, differences);
        }
        return differences;
    }

    /** Every read of the case's text, and of what is written of it, each difference under {@code whose} name. */
    private static void read(Case c, boolean fragment, String whose, Reads parser, Reads again,
                             List<String> every) {
        List<String> differences = new ArrayList<>();
        List<Read> reads = new ArrayList<>();
        if (c.input() != null) {
            text(c, fragment, parser, reads, differences);
            if (!lone(c.input())) {
                octets(c, fragment, parser, c.input().getBytes(StandardCharsets.UTF_8), c.input(), reads, differences);
            }
        } else {
            octets(c, fragment, parser, c.octets(), null, reads, differences);
        }
        for (Read read : reads) {
            read.judge(c, differences);
        }
        if (c.accepted() != null) {
            List<String> tokens = strings(c.accepted());
            made(tokens, differences);
            JsonPointer of = JsonPointer.of(tokens);
            if (c.input() != null) {
                JsonPointer read = parser.parse(c.input());
                written(fragment, again, read, c.written(), differences);
                derived(fragment, read, c.written(), differences);
                if (!read.equals(of)) {
                    differences.add("parse read a pointer not equal to JsonPointer.of(" + show(tokens) + ")");
                }
            }
            written(fragment, again, of, c.written(), differences);
            derived(fragment, of, c.written(), differences);
        }
        differences.forEach(difference -> every.add(whose + difference));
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

    /**
     * A value whose token holds a lone surrogate, of which no pointer is made: each way of making one refuses. A writer's
     * refusal is held to the verdict alone, the case's reason being its name for why, so the refusal is the port's own
     * {@code IllegalArgumentException} and carries no reason as data.
     */
    private static void refusedTokens(List<String> tokens, Case c, List<String> differences) {
        List<Map.Entry<String, Supplier<JsonPointer>>> makers = List.of(
                Map.entry("JsonPointer.of(String...)", () -> JsonPointer.of(tokens.toArray(String[]::new))),
                Map.entry("JsonPointer.of(List)", () -> JsonPointer.of(tokens)),
                Map.entry("EMPTY.child(...)", () -> built(tokens)));
        for (Map.Entry<String, Supplier<JsonPointer>> maker : makers) {
            try {
                JsonPointer made = maker.getValue().get();
                differences.add(maker.getKey() + " made " + show(made.tokens()) + ", expected " + expected(c));
            } catch (IllegalArgumentException e) {
                // Refused, which is the whole of what the case asks of a writer.
            } catch (RuntimeException e) {
                differences.add(maker.getKey() + " raised " + e + ", expected " + expected(c));
            }
        }
    }

    /** The text as a {@code String} and a {@code StringBuilder}, whole and over a range of a larger text. */
    private static void text(Case c, boolean fragment, Reads parser, List<Read> reads, List<String> differences) {
        String text = c.input();
        String before = fragment ? BEFORE_FRAGMENT : BEFORE_TEXT;
        String buffer = before + text + (fragment ? AFTER_FRAGMENT : AFTER_TEXT);
        int from = before.length();
        int to = from + text.length();
        reads.add(new Read("parse(String)", text, 0, false, () -> parser.parse(text).tokens()));
        reads.add(new Read("parse(StringBuilder)", text, 0, false,
                () -> parser.parse(new StringBuilder(text)).tokens()));
        reads.add(new Read("parse(String, from, to)", text, from, false,
                () -> parser.parse(buffer, from, to).tokens()));
        reads.add(new Read("reading(fold, throwing()).parse(text)", text, 0, false,
                () -> parser.reading(collect(null), JsonPointerRefusal.throwing()).parse(text)));
        reads.add(new Read("reading(fold, throwing()).parse(text, start)", text, 0, false,
                () -> parser.reading(collect(null), JsonPointerRefusal.throwing()).parse(text, new ArrayList<>())));
        present("tryParse(String)", parser.tryParse(text), c, differences);
        present("tryParse(String, from, to)", parser.tryParse(buffer, from, to), c, differences);
        verdict("isValid(String)", parser.isValid(text), c, differences);
        verdict("isValid(String, from, to)", parser.isValid(buffer, from, to), c, differences);
        functions("reading(value, refusal).parse(text)", c, text, 0, 0, text.length(), false,
                (value, refusal) -> parser.reading(value, refusal).parse(text), differences);
        functions("reading(value, refusal).parse(text, start)", c, text, 0, 0, text.length(), false,
                (value, refusal) -> parser.reading(value, refusal).parse(text, new ArrayList<>()), differences);
        functions("reading(value, refusal).parse(StringBuilder, from, to)", c, text, from, from, to, false,
                (value, refusal) -> parser.reading(value, refusal).parse(new StringBuilder(buffer), from, to),
                differences);
        functions("reading(value, refusal).parse(String, from, to, start)", c, text, from, from, to, false,
                (value, refusal) -> parser.reading(value, refusal).parse(buffer, from, to, new ArrayList<>()),
                differences);
        tried("reading(value, refusal).tryParse(String, from, to)", c,
                refusal -> parser.reading(collect(null), refusal).tryParse(buffer, from, to), differences);
    }

    /**
     * The octets, whole and over a range of a larger array. {@code text} is the text they are the UTF-8 of, whose
     * code-point index the case states, or null where the case states the octets and an octet index.
     */
    private static void octets(Case c, boolean fragment, Reads parser, byte[] octets, String text, List<Read> reads,
                               List<String> differences) {
        byte[] before = fragment ? BEFORE_FRAGMENT.getBytes(StandardCharsets.US_ASCII) : BEFORE_TEXT_OCTETS;
        byte[] after = fragment ? AFTER_FRAGMENT.getBytes(StandardCharsets.US_ASCII) : AFTER_TEXT_OCTETS;
        byte[] buffer = new byte[before.length + octets.length + after.length];
        System.arraycopy(before, 0, buffer, 0, before.length);
        System.arraycopy(octets, 0, buffer, before.length, octets.length);
        System.arraycopy(after, 0, buffer, before.length + octets.length, after.length);
        int from = before.length;
        int to = from + octets.length;
        String kind = text == null ? "octets" : "UTF-8";
        reads.add(new Read("parse(byte[] " + kind + ", 0, length)", text, 0, true,
                () -> parser.parse(octets, 0, octets.length).tokens()));
        reads.add(new Read("parse(byte[] " + kind + ", from, to)", text, from, true,
                () -> parser.parse(buffer, from, to).tokens()));
        reads.add(new Read("reading(fold, throwing()).parse(byte[] " + kind + ", from, to)", text, from, true,
                () -> parser.reading(collect(null), JsonPointerRefusal.throwing()).parse(buffer, from, to)));
        present("tryParse(byte[] " + kind + ")", parser.tryParse(buffer, from, to), c, differences);
        verdict("isValid(byte[] " + kind + ")", parser.isValid(buffer, from, to), c, differences);
        functions("reading(value, refusal).parse(byte[] " + kind + ", from, to)", c, text, from, from, to, true,
                (value, refusal) -> parser.reading(value, refusal).parse(buffer, from, to), differences);
        functions("reading(value, refusal).parse(byte[] " + kind + ", from, to, start)", c, text, from, from, to,
                true, (value, refusal) -> parser.reading(value, refusal).parse(buffer, from, to, new ArrayList<>()),
                differences);
        tried("reading(value, refusal).tryParse(byte[] " + kind + ")", c,
                refusal -> parser.reading(collect(null), refusal).tryParse(buffer, from, to), differences);
    }

    /**
     * A fold that collects the tokens it is handed, from a list of its own where a parse is given none, counting its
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

    /** {@code tryParse} of a parser reading with a fold: the tokens, or empty, and the parser's refusal never called. */
    private static void tried(String name, Case c, Function<JsonPointerRefusal<List<String>>,
            Optional<List<String>>> call, List<String> differences) {
        boolean[] called = new boolean[1];
        Optional<List<String>> read = call.apply(JsonPointerRefusal.of(
                (t, f, e, reason, index) -> {
                    called[0] = true;
                    return null;
                },
                (t, f, e, constraint, bound) -> {
                    called[0] = true;
                    return null;
                }));
        if (called[0]) {
            differences.add(name + " called the parser's refusal");
        }
        if (read.isPresent() != (c.accepted() != null)) {
            differences.add(name + (read.isPresent() ? " accepted" : " refused") + ", expected " + expected(c));
        } else if (read.isPresent() && !read.get().equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read.get()) + ", expected " + expected(c));
        }
    }

    /** One raising entry point, whose index is turned to the case's unit as {@link #answered} says. */
    private record Read(String name, String text, int offset, boolean octets, Supplier<List<String>> call) {

        void judge(Case c, List<String> differences) {
            List<String> tokens;
            try {
                tokens = call.get();
            } catch (JsonPointerParserException e) {
                Refused refused = switch (e) {
                    case JsonPointerSyntaxException syntax -> new Refused(syntax.reason(), syntax.index(), null, 0);
                    case JsonPointerConstraintException length -> new Refused(null, 0, length.constraint(),
                            length.bound());
                };
                refused(name, c, text, offset, octets, refused, differences);
                return;
            } catch (RuntimeException e) {
                differences.add(name + " raised " + e + ", expected " + expected(c));
                return;
            }
            if (c.accepted() == null) {
                differences.add(name + " accepted " + show(tokens) + ", expected " + expected(c));
            } else if (!tokens.equals(strings(c.accepted()))) {
                differences.add(name + " read " + show(tokens) + ", expected " + show(strings(c.accepted())));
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
     * The caller's functions: the refusal receives what the exception would carry, and the range it was given, and the
     * fold is never called for a text refused.
     */
    private static void functions(String name, Case c, String text, int offset, int from, int to, boolean octets,
                                  Functions call, List<String> differences) {
        Refused[] got = new Refused[1];
        int[] calls = new int[1];
        JsonPointerRefusal<List<String>> refusal = new JsonPointerRefusal<>() {

            @Override
            public List<String> syntax(CharSequence t, int f, int e, Reason reason, int index) {
                return told(f, e, new Refused(reason, index, null, 0));
            }

            @Override
            public List<String> length(CharSequence t, int f, int e, Constraint constraint, int bound) {
                return told(f, e, new Refused(null, 0, constraint, bound));
            }

            private List<String> told(int f, int e, Refused refused) {
                if (f != from || e != to) {
                    differences.add(name + " handed its refusal the range [" + f + ", " + e + "), not [" + from + ", "
                            + to + ")");
                }
                got[0] = refused;
                return null;
            }
        };
        List<String> read = call.parse(collect(calls), refusal);
        if (got[0] != null) {
            refused(name, c, text, offset, octets, got[0], differences);
            if (calls[0] != 0) {
                differences.add(name + " folded " + calls[0] + " tokens of a text it refused");
            }
        } else if (c.accepted() == null) {
            differences.add(name + " accepted " + show(read) + ", expected " + expected(c));
        } else if (!read.equals(strings(c.accepted()))) {
            differences.add(name + " read " + show(read) + ", expected " + show(strings(c.accepted())));
        }
    }

    @FunctionalInterface
    private interface Functions {
        List<String> parse(JsonPointerValue<List<String>> value, JsonPointerRefusal<List<String>> refusal);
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

    /** Every writer of the form, and the text written read back to the same pointer. */
    private static void written(boolean fragment, Reads again, JsonPointer pointer, String expected,
                                List<String> differences) {
        String what = (fragment ? "fragment" : "text") + " of " + show(pointer.tokens());
        byte[] octets = expected.getBytes(fragment ? StandardCharsets.US_ASCII : StandardCharsets.UTF_8);
        byte[] into = new byte[octets.length + 3];
        int end;
        if (fragment) {
            same(what + ": fragment()", expected, pointer.fragment(), differences);
            if (pointer.fragmentOctets() != octets.length) {
                differences.add(what + ": fragmentOctets() is " + pointer.fragmentOctets() + ", not " + octets.length);
            }
            end = pointer.writeFragment(into, 2);
            if (!again.parse(expected).equals(pointer)) {
                differences.add(what + ": parse(" + HubSuite.show(expected) + ") is another pointer");
            }
        } else {
            same(what + ": text()", expected, pointer.text(), differences);
            same(what + ": toString()", expected, pointer.toString(), differences);
            StringBuilder builder = new StringBuilder("ab");
            pointer.writeText(builder);
            same(what + ": writeText(StringBuilder)", "ab" + expected, builder.toString(), differences);
            if (pointer.textOctets() != octets.length) {
                differences.add(what + ": textOctets() is " + pointer.textOctets() + ", not " + octets.length);
            }
            end = pointer.writeText(into, 2);
            if (!again.parse(expected).equals(pointer)) {
                differences.add(what + ": parse(" + HubSuite.show(expected) + ") is another pointer");
            }
        }
        if (end != 2 + octets.length || !Arrays.equals(Arrays.copyOfRange(into, 2, 2 + octets.length), octets)) {
            differences.add(what + ": " + (fragment ? "writeFragment" : "writeText") + "(byte[], 2) wrote "
                    + HubSuite.describe(Arrays.copyOfRange(into, 2, Math.max(2, Math.min(end, into.length))))
                    + " and returned " + end);
        }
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
