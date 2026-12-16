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
import io.ltr8.unicode.units.CodePoints;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.Optional;

/**
 * A parser of JSON Pointers in one form, with a limit on the length of the text it takes, and the value function and
 * refusal it answers with: of the pointer's text from {@link JsonPointer#parser()}, and of a URI fragment identifier
 * from {@link JsonPointer#fragmentParser()}. {@link JsonPointer}'s {@code parse} and {@code parseFragment},
 * {@code tryParse} and {@code isValid} are the reads of a parser of the defaults. Immutable, and safe to share between
 * threads where its two functions are.
 *
 * <p>The length of a text is its code points, as it is written: a {@code ~0} is two and a {@code %C3%A9} six, a
 * character beyond U+FFFF one and a surrogate that is not half of a pair one. Of octets it is the code points they
 * decode to, each maximal subpart of an ill-formed sequence one. A range is held to its own length.
 *
 * <table>
 * <caption>The limits of each form, in code points</caption>
 * <tr><th></th><th>{@code maxLength} by default</th><th>The greatest {@code maxLength}</th></tr>
 * <tr><td>{@link JsonPointer#parser()}</td><td>1,024</td><td>8,192</td></tr>
 * <tr><td>{@link JsonPointer#fragmentParser()}</td><td>8,192</td><td>65,536</td></tr>
 * </table>
 *
 * <p>The length is judged first. A text of a length the parser does not take is refused for that, whatever else is
 * wrong with it, with a {@link JsonPointerConstraintException}.
 *
 * <p>The caller decides what a parse builds, once, on the builder: {@link Builder#reading} takes the
 * {@link JsonPointerValue} that folds the tokens and the {@link JsonPointerRefusal} that answers a refusal, and a
 * parser built without it makes a {@link JsonPointer} and throws. {@link #parse} answers through the two, and a form
 * of it takes the value the fold starts from. {@link #tryParse} folds with the value function and answers a refusal
 * itself; {@link #isValid} calls neither function. The text is read in place, and the same two functions serve a
 * {@link CharSequence} and octets: over octets each is handed them as a {@code CharSequence} whose every character is
 * the octet of its value.
 *
 * @param <T> the value a parse returns
 */
public final class JsonPointerParser<T> {

    private static final int DEFAULT_TEXT_LENGTH = 1_024;
    private static final int DEFAULT_FRAGMENT_LENGTH = 8_192;
    /** How many times its default a limit may be set to. */
    private static final int UPPER_BOUND = 8;

    /** The parsers behind {@link JsonPointer}'s own reads. */
    static final JsonPointerParser<JsonPointer> TEXT = JsonPointer.parser().build();
    static final JsonPointerParser<JsonPointer> FRAGMENT = JsonPointer.fragmentParser().build();

    /** Judgements beside {@link PointerScanner}'s, below any refusal of its own. */
    private static final long TOO_SHORT = Long.MIN_VALUE;
    private static final long TOO_LONG = Long.MIN_VALUE + 1;

    private final boolean fragment;
    private final int minLength;
    private final int maxLength;
    private final JsonPointerValue<T> value;
    private final JsonPointerRefusal<T> refusal;
    /** Whether {@code value} is {@link JsonPointerValue#pointer()}, whose pointer is built with its array sized once. */
    private final boolean pointer;

    private JsonPointerParser(Builder<T> options) {
        fragment = options.fragment;
        minLength = options.minLength;
        maxLength = options.maxLength;
        value = options.value;
        refusal = options.refusal;
        pointer = options.value == JsonPointerValue.pointer();
    }

    /**
     * The options of a {@link JsonPointerParser}, and the value function and refusal it answers with. An option given
     * twice is the second. {@link #build()} judges them together, so they may be given in any order.
     *
     * @param <T> the value a parse of the parser built returns
     */
    public static final class Builder<T> {

        private final boolean fragment;
        private final int upperBound;
        private final JsonPointerValue<T> value;
        private final JsonPointerRefusal<T> refusal;
        private int minLength;
        private int maxLength;

        Builder(boolean fragment, JsonPointerValue<T> value, JsonPointerRefusal<T> refusal) {
            this.fragment = fragment;
            this.value = value;
            this.refusal = refusal;
            maxLength = fragment ? DEFAULT_FRAGMENT_LENGTH : DEFAULT_TEXT_LENGTH;
            upperBound = UPPER_BOUND * maxLength;
        }

        /**
         * A builder of these options whose parser folds the tokens with {@code value} and answers a refusal with
         * {@code refusal}, in place of {@link JsonPointerValue#pointer()} and {@link JsonPointerRefusal#throwing()}.
         * This builder is left as it was, so that no reference to it builds a parser of another value than its type
         * says.
         *
         * @throws NullPointerException if an argument is null
         */
        public <U> Builder<U> reading(JsonPointerValue<U> value, JsonPointerRefusal<U> refusal) {
            Builder<U> reading = new Builder<>(fragment, Objects.requireNonNull(value, "value"),
                    Objects.requireNonNull(refusal, "refusal"));
            reading.minLength = minLength;
            reading.maxLength = maxLength;
            return reading;
        }

        /**
         * The greatest length of a text, in code points: 1,024 unless it is given and 8,192 at most for a pointer's
         * text, and 8,192 and 65,536 for a fragment. At 0 the parser takes the empty text alone.
         */
        public Builder<T> maxLength(int maxLength) {
            this.maxLength = maxLength;
            return this;
        }

        /** The least length of a text, in code points: 0 unless it is given, which is none. */
        public Builder<T> minLength(int minLength) {
            this.minLength = minLength;
            return this;
        }

        /**
         * The parser of these options and these functions.
         *
         * @throws IllegalArgumentException if either option is negative, {@code maxLength} is greater than its upper
         *         bound, or {@code minLength} is greater than {@code maxLength}, given or by default
         */
        public JsonPointerParser<T> build() {
            if (minLength < 0) {
                throw new IllegalArgumentException("minLength is negative: " + minLength);
            }
            if (maxLength < 0) {
                throw new IllegalArgumentException("maxLength is negative: " + maxLength);
            }
            if (maxLength > upperBound) {
                throw new IllegalArgumentException("maxLength, " + maxLength + ", is greater than " + upperBound
                        + ", the most it may be");
            }
            if (minLength > maxLength) {
                throw new IllegalArgumentException("minLength, " + minLength + ", is greater than maxLength, "
                        + maxLength);
            }
            return new JsonPointerParser<>(this);
        }
    }

    /**
     * What the value function folds of the tokens of the pointer {@code text} holds, from its
     * {@link JsonPointerValue#start()}, and otherwise what the refusal answers: as {@link JsonPointer#parse} or
     * {@link JsonPointer#parseFragment} reads, under this parser's limits. The whole text is judged before the value
     * function is first called, and whatever either function returns or throws is the parse's. With the builder's
     * defaults it is the pointer, and a refusal throws.
     *
     * @throws JsonPointerConstraintException with the default refusal, if the text is of a length this parser does not
     *         take
     * @throws JsonPointerSyntaxException with the default refusal, if the text is not a pointer in the form this parser
     *         reads
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #parse(CharSequence)} of the text {@code text} holds over {@code [from, to)}. A refusal's index is into
     * {@code text}, not into the range.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(text, from, to, judged) : fold(text, from, to, (int) judged, value.start());
    }

    /**
     * {@link #parse(CharSequence)} of the octets of {@code text} over {@code [from, to)}, read in place as
     * {@link JsonPointer#parse(byte[], int, int)} or {@link JsonPointer#parseFragment(byte[], int, int)} reads them. A
     * refusal's index counts octets into {@code text}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(new Octets(text), from, to, judged)
                : fold(text, from, to, (int) judged, value.start());
    }

    /**
     * {@link #parse(CharSequence)} with the fold begun from {@code start}, not from the value function's start: the
     * document a pointer is evaluated in, or a value of the caller's own for this parse. With the builder's defaults,
     * the pointer of {@code start}'s tokens and then the text's.
     *
     * @param start the value of the empty pointer, which the first token is given and the parse answers where there
     *        is none, null included, whatever the value function; null is the caller's to give
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, T start) {
        return parse(text, 0, Objects.requireNonNull(text, "text").length(), start);
    }

    /**
     * {@link #parse(CharSequence, Object)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(CharSequence text, int from, int to, T start) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(text, from, to, judged) : fold(text, from, to, (int) judged, start);
    }

    /**
     * {@link #parse(CharSequence, Object)} of the octets of {@code text} over {@code [from, to)}, read as
     * {@link #parse(byte[], int, int)} reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public T parse(byte[] text, int from, int to, T start) {
        long judged = judge(text, from, to);
        return judged < 0 ? refuse(new Octets(text), from, to, judged) : fold(text, from, to, (int) judged, start);
    }

    /**
     * What the value function folds of the tokens of the pointer {@code text} holds, from its start, or empty where
     * {@link #parse(CharSequence)} would refuse it. The refusal is never called: a refusal is answered empty. A fold
     * that returns null is answered empty too.
     *
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text) {
        return tryParse(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #tryParse(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(CharSequence text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.ofNullable(fold(text, from, to, (int) judged, value.start()));
    }

    /**
     * {@link #tryParse(CharSequence)} of the octets over {@code [from, to)}, read as {@link #parse(byte[], int, int)}
     * reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     * @throws NullPointerException if {@code text} is null
     */
    public Optional<T> tryParse(byte[] text, int from, int to) {
        long judged = judge(text, from, to);
        return judged < 0 ? Optional.empty() : Optional.ofNullable(fold(text, from, to, (int) judged, value.start()));
    }

    /** Whether {@code text} is a pointer this parser takes; neither the value function nor the refusal is called. */
    public boolean isValid(CharSequence text) {
        return isValid(text, 0, Objects.requireNonNull(text, "text").length());
    }

    /**
     * {@link #isValid(CharSequence)} of the text {@code text} holds over {@code [from, to)}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(CharSequence text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    /**
     * {@link #isValid(CharSequence)} of the octets over {@code [from, to)}, read as {@link #parse(byte[], int, int)}
     * reads them.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code text}
     */
    public boolean isValid(byte[] text, int from, int to) {
        return judge(text, from, to) >= 0;
    }

    @SuppressWarnings("unchecked")
    private T fold(CharSequence text, int from, int to, int count, T start) {
        if (pointer) {
            return (T) build(text, from, to, count, (JsonPointer) start);
        }
        T result = start;
        int at = from;
        while (at < to) {
            int first = at + PointerScanner.separator(text, at, fragment);
            long next = fragment ? PointerScanner.nextFragment(text, first, to)
                    : PointerScanner.nextText(text, first, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) == 0) {
                result = value.token(result, text, first, at);
            } else {
                String token = fragment ? PointerScanner.decodeFragment(text, first, at)
                        : PointerScanner.decodeText(text, first, at);
                result = value.token(result, token, 0, token.length());
            }
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private T fold(byte[] text, int from, int to, int count, T start) {
        if (pointer) {
            return (T) build(text, from, to, count, (JsonPointer) start);
        }
        T result = start;
        // A token in place is handed as a view of the octets, made once for the parse and only where one is.
        Octets view = null;
        int at = from;
        while (at < to) {
            int first = at + PointerScanner.separator(text, at, fragment);
            long next = fragment ? PointerScanner.nextFragment(text, first, to)
                    : PointerScanner.nextText(text, first, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) == 0) {
                if (view == null) {
                    view = new Octets(text);
                }
                result = value.token(result, view, first, at);
            } else {
                String token = fragment ? PointerScanner.decodeFragment(text, first, at)
                        : PointerScanner.decodeText(text, first, at);
                result = value.token(result, token, 0, token.length());
            }
        }
        return result;
    }

    /** The scan of a text of a length this parser takes, and otherwise what is wrong with its length. */
    private long judge(CharSequence text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length());
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    private long judge(byte[] text, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(text, "text").length);
        if (CodePoints.isShorterThan(text, from, to, minLength)) {
            return TOO_SHORT;
        }
        if (CodePoints.isLongerThan(text, from, to, maxLength)) {
            return TOO_LONG;
        }
        return fragment ? PointerScanner.scanFragment(text, from, to) : PointerScanner.scanText(text, from, to);
    }

    private T refuse(CharSequence text, int from, int to, long judged) {
        if (judged == TOO_LONG) {
            return refusal.length(text, from, to, Constraint.MAX_LENGTH, maxLength);
        }
        if (judged == TOO_SHORT) {
            return refusal.length(text, from, to, Constraint.MIN_LENGTH, minLength);
        }
        return refusal.syntax(text, from, to, PointerScanner.reason(judged), PointerScanner.index(judged));
    }

    private JsonPointer build(CharSequence text, int from, int to, int count, JsonPointer start) {
        if (count == 0) {
            return start;
        }
        JsonPointer base = start == null ? JsonPointer.EMPTY : start;
        return fragment ? buildFragment(text, from, to, count, base) : buildText(text, from, to, count, base);
    }

    private JsonPointer build(byte[] text, int from, int to, int count, JsonPointer start) {
        if (count == 0) {
            return start;
        }
        JsonPointer base = start == null ? JsonPointer.EMPTY : start;
        return fragment ? buildFragment(text, from, to, count, base) : buildText(text, from, to, count, base);
    }

    private static String[] extend(JsonPointer base, int count) {
        String[] tokens = new String[base.tokens.length + count];
        System.arraycopy(base.tokens, 0, tokens, 0, base.tokens.length);
        return tokens;
    }

    /** A judged text's pointer; a whole {@code String} is held as its text, which a pointer has one of. */
    private static JsonPointer buildText(CharSequence text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0 ? text.subSequence(start, at).toString()
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, base.tokens.length == 0 && text instanceof String whole && from == 0
                && to == whole.length() ? whole : null);
    }

    private static JsonPointer buildText(byte[] text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
            int start = at + 1;
            long next = PointerScanner.nextText(text, start, to);
            at = (int) next;
            tokens[k] = (next & PointerScanner.DECODE) == 0
                    ? new String(text, start, at - start, StandardCharsets.ISO_8859_1)
                    : PointerScanner.decodeText(text, start, at);
        }
        return new JsonPointer(tokens, null);
    }

    private static JsonPointer buildFragment(Object text, int from, int to, int count, JsonPointer base) {
        String[] tokens = extend(base, count);
        int at = from;
        for (int k = base.tokens.length; k < tokens.length; k++) {
            int start = at + PointerScanner.separator(text, at, true);
            long next = PointerScanner.nextFragment(text, start, to);
            at = (int) next;
            if ((next & PointerScanner.DECODE) != 0) {
                tokens[k] = PointerScanner.decodeFragment(text, start, at);
            } else if (text instanceof byte[] octets) {
                tokens[k] = new String(octets, start, at - start, StandardCharsets.ISO_8859_1);
            } else {
                tokens[k] = ((CharSequence) text).subSequence(start, at).toString();
            }
        }
        return new JsonPointer(tokens, null);
    }

    /**
     * Octets read as text, each the character of its value, so that an index into it is an index into the array. A
     * view, made for a caller's function: what it returns from {@code toString} and {@code subSequence} is a copy.
     */
    private static final class Octets implements CharSequence {

        private final byte[] octets;

        Octets(byte[] octets) {
            this.octets = octets;
        }

        @Override
        public int length() {
            return octets.length;
        }

        @Override
        public char charAt(int index) {
            return (char) (octets[index] & 0xFF);
        }

        @Override
        public CharSequence subSequence(int start, int end) {
            Objects.checkFromToIndex(start, end, octets.length);
            return new String(octets, start, end - start, StandardCharsets.ISO_8859_1);
        }

        @Override
        public String toString() {
            return new String(octets, StandardCharsets.ISO_8859_1);
        }
    }
}
