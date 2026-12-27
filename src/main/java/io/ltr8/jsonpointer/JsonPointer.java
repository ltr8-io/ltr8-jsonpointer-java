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

import io.ltr8.unicode.units.Utf16;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A JSON Pointer, RFC 6901: a sequence of zero or more reference tokens, each a string of Unicode code points, the
 * empty string included. Immutable, equal by its tokens, and safe to share between threads.
 *
 * <p>It is written in two forms. Its <b>text</b> (§3) puts a {@code /} before each token and writes a {@code ~} in a
 * token as {@code ~0} and a {@code /} as {@code ~1}: {@code /a~1b/m~0n} is the tokens {@code a/b} and {@code m~n}. A
 * pointer has one text, so the text read and the text written are the same. Its <b>fragment</b> (§6) is the text in
 * UTF-8 with every octet RFC 3986's {@code fragment} does not admit percent-encoded: {@code /c%25d} is the token
 * {@code c%d}. The fragment is the part of a URI after its {@code #}, and does not include the {@code #}.
 *
 * <p>A {@link JsonPointerFormat} reads a pointer from either form and writes it, under its options: a bound on the
 * text's length among them, 1,024 code points for a pointer's text and 8,192 for a fragment unless it is given another.
 * {@link #text()} and {@link #fragment()} are the two forms of any pointer, whatever its length. Every function here
 * refuses a null argument with a {@link NullPointerException} naming it.
 *
 * <p>Nothing here evaluates a pointer against a document. A caller evaluating one takes the tokens, or folds them as
 * they are read with a {@link JsonPointerValue}, and judges a token against an array with {@link #arrayIndex} and
 * {@link #isAfterLast}, §4's rule.
 */
public final class JsonPointer {

    /** The pointer of no tokens, whose text and fragment are empty: the whole document. */
    public static final JsonPointer EMPTY = new JsonPointer(new String[0], "");

    /** 2<sup>53</sup> - 1, which every port holds exactly in its native number, JavaScript's included. */
    private static final long MAX_ARRAY_INDEX = (1L << 53) - 1;
    private static final int MAX_ARRAY_INDEX_DIGITS = 16;

    final String[] tokens;
    /** The text, held from a read of a whole {@code String} or once {@link #text()} has made it. */
    private String text;

    JsonPointer(String[] tokens, String text) {
        this.tokens = tokens;
        this.text = text;
    }

    /** The text where this pointer holds it, and otherwise null, so that a writer need not make it. */
    String heldText() {
        return text;
    }

    /**
     * The pointer of {@code tokens}, in order.
     *
     * @throws IllegalArgumentException if a token holds a surrogate that is not half of a pair, and so is not a
     *         string of code points
     * @throws NullPointerException if {@code tokens} or a token is null
     */
    public static JsonPointer of(String... tokens) {
        return ofCopy(Objects.requireNonNull(tokens, "tokens").clone());
    }

    /**
     * The pointer of {@code tokens}, in order, as {@link #of(String...)} makes it.
     *
     * @throws IllegalArgumentException if a token is not a string of code points
     * @throws NullPointerException if {@code tokens} or a token is null
     */
    public static JsonPointer of(List<String> tokens) {
        return ofCopy(Objects.requireNonNull(tokens, "tokens").toArray(new String[0]));
    }

    /** From an array no caller holds. */
    private static JsonPointer ofCopy(String[] tokens) {
        for (String token : tokens) {
            checkToken(token);
        }
        return tokens.length == 0 ? EMPTY : new JsonPointer(tokens, null);
    }

    private static String checkToken(String token) {
        int lone = Utf16.loneSurrogateIndex(Objects.requireNonNull(token, "token"));
        if (lone >= 0) {
            throw new IllegalArgumentException("a token holds a lone surrogate at index " + lone);
        }
        return token;
    }

    // ---- §4's array index ----

    /** Whether {@code token} is an array index by §4's {@code array-index}: {@code 0}, or digits not led by {@code 0}. */
    public static boolean isArrayIndex(CharSequence token) {
        return isArrayIndex(token, 0, Objects.requireNonNull(token, "token").length());
    }

    /**
     * Whether the token {@code token} holds over {@code [from, to)} is an array index by §4's {@code array-index}:
     * {@code 0}, or one or more of the digits {@code 0} to {@code 9} of ASCII, the first not {@code 0}. Of any length:
     * see {@link #arrayIndex(CharSequence, int, int)} for its value.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code token}
     */
    public static boolean isArrayIndex(CharSequence token, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(token, "token").length());
        if (from == to) {
            return false;
        }
        char first = PointerScanner.charAt(token, from);
        if (first == '0') {
            return to - from == 1;
        }
        if (first < '1' || first > '9') {
            return false;
        }
        for (int i = from + 1; i < to; i++) {
            char c = PointerScanner.charAt(token, i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    /** {@link #arrayIndex(CharSequence, int, int)} of the whole of {@code token}. */
    public static long arrayIndex(CharSequence token) {
        return arrayIndex(token, 0, Objects.requireNonNull(token, "token").length());
    }

    /**
     * The value of the array index the token {@code token} holds over {@code [from, to)}, from 0 to
     * 2<sup>53</sup> - 1, and -1 where it is not an array index or its value is greater. The bound is the greatest
     * integer every port of this library holds exactly, so an index past it is refused the same way in each; no
     * array a JSON document holds reaches it.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code token}
     */
    public static long arrayIndex(CharSequence token, int from, int to) {
        if (!isArrayIndex(token, from, to) || to - from > MAX_ARRAY_INDEX_DIGITS) {
            return -1;
        }
        long index = 0;
        for (int i = from; i < to; i++) {
            index = index * 10 + (PointerScanner.charAt(token, i) - '0');
        }
        return index > MAX_ARRAY_INDEX ? -1 : index;
    }

    /**
     * Whether {@code token} is {@code -}, which §4 makes the element after an array's last: an element no array holds,
     * so what it means is for an application of JSON Pointer to say.
     */
    public static boolean isAfterLast(CharSequence token) {
        return isAfterLast(token, 0, Objects.requireNonNull(token, "token").length());
    }

    /**
     * Whether the token {@code token} holds over {@code [from, to)} is {@code -}.
     *
     * @throws IndexOutOfBoundsException if the range is not within {@code token}
     */
    public static boolean isAfterLast(CharSequence token, int from, int to) {
        Objects.checkFromToIndex(from, to, Objects.requireNonNull(token, "token").length());
        return to - from == 1 && PointerScanner.charAt(token, from) == '-';
    }

    // ---- The value ----

    /** The number of reference tokens. */
    public int size() {
        return tokens.length;
    }

    /**
     * The reference token at {@code index}, from 0, decoded: no escape, no percent-encoding.
     *
     * @throws IndexOutOfBoundsException if {@code index} is not within {@link #size()}
     */
    public String token(int index) {
        return tokens[Objects.checkIndex(index, tokens.length)];
    }

    /** The reference tokens in order, decoded, as an immutable list made on each call. */
    public List<String> tokens() {
        return List.of(tokens);
    }

    /**
     * This pointer without its last token.
     *
     * @throws IllegalStateException if this pointer has no token
     */
    public JsonPointer parent() {
        if (tokens.length == 0) {
            throw new IllegalStateException("the empty pointer has no parent");
        }
        return tokens.length == 1 ? EMPTY : new JsonPointer(Arrays.copyOf(tokens, tokens.length - 1), null);
    }

    /**
     * This pointer with {@code token} after its last token.
     *
     * @throws IllegalArgumentException if {@code token} is not a string of code points
     * @throws NullPointerException if {@code token} is null
     */
    public JsonPointer child(String token) {
        String[] child = Arrays.copyOf(tokens, tokens.length + 1);
        child[tokens.length] = checkToken(token);
        return new JsonPointer(child, null);
    }

    /**
     * The text, §3: a {@code /} before each token, {@code ~} written {@code ~0} and {@code /} written {@code ~1}.
     *
     * @throws OutOfMemoryError if the text is longer than a {@code String} can be
     */
    public String text() {
        String held = text;
        if (held == null) {
            StringBuilder out = new StringBuilder(textCapacity());
            PointerText.appendText(out, tokens);
            text = held = out.toString();
        }
        return held;
    }

    /** The characters {@link #text()} makes room for: {@link PointerText#textCapacity}. */
    int textCapacity() {
        return PointerText.textCapacity(tokens);
    }

    /**
     * The octets of the text in UTF-8: what a {@link JsonPointerFormat} of the text form writes into a {@code byte[]}.
     *
     * @throws ArithmeticException if they are more than {@link Integer#MAX_VALUE}
     */
    public int textOctets() {
        return Math.toIntExact(PointerText.countText(tokens));
    }

    /**
     * The fragment, §6, without a {@code #}: the {@link #text()} in UTF-8, each octet RFC 3986's {@code fragment}
     * does not admit as itself percent-encoded in upper case, as RFC 3986 §2.1 recommends, and every other written
     * as it is. A fragment has many spellings; this is the one with the fewest percent-encodings.
     *
     * @throws ArithmeticException if the fragment is longer than {@link Integer#MAX_VALUE}, as {@link #fragmentOctets()}
     * @throws OutOfMemoryError if it is not, and is longer than an array can be
     */
    public String fragment() {
        byte[] octets = new byte[fragmentOctets()];
        PointerText.encodeFragment(tokens, octets, 0);
        return new String(octets, StandardCharsets.ISO_8859_1);
    }

    /**
     * The octets of the {@link #fragment()}, each an ASCII character: what a {@link JsonPointerFormat} of the fragment
     * form writes into a {@code byte[]}.
     *
     * @throws ArithmeticException if they are more than {@link Integer#MAX_VALUE}
     */
    public int fragmentOctets() {
        return Math.toIntExact(PointerText.countFragment(tokens));
    }

    /** Equal where {@code other} is a pointer of the same tokens in the same order. */
    @Override
    public boolean equals(Object other) {
        return other instanceof JsonPointer pointer && Arrays.equals(tokens, pointer.tokens);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(tokens);
    }

    /** The {@link #text()}. */
    @Override
    public String toString() {
        return text();
    }
}
