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

import io.ltr8.unicode.units.Utf8;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * The text and the fragment written from a pointer's tokens, decoded and each a string of code points: what a
 * {@link JsonPointer} writes of its own tokens and a {@link JsonPointerFormat} of a caller's.
 */
final class PointerText {

    private static final byte[] HEX = "0123456789ABCDEF".getBytes(StandardCharsets.US_ASCII);
    /**
     * The most octets one UTF-16 unit of a token is written in: in the text, 3 for a unit of the BMP past U+07FF, a
     * surrogate pair's 4 being 2 a unit; in the fragment, each of those 3 percent-encoded.
     */
    private static final int MAX_TEXT_OCTETS = 3;
    private static final int MAX_FRAGMENT_OCTETS = 9;
    /** Characters unescaped from which a text's builder is sized by a count: eight times it is well within an int. */
    private static final int LONG_TEXT = 1 << 26;

    private PointerText() {
    }

    /**
     * The length in code points of the text, or of the fragment, of {@code tokens}, as a read counts it: the text's
     * code points, an escape two; the fragment's characters, each ASCII. It counts no further than past {@code limit},
     * and answers {@code limit + 1} where the length is greater, so that a long pointer is judged at the cost of its
     * bound.
     */
    static long length(CharSequence[] tokens, boolean fragment, long limit) {
        long length = 0;
        for (CharSequence token : tokens) {
            length++;
            for (int i = 0; i < token.length() && length <= limit; i++) {
                char c = PointerScanner.charAt(token, i);
                if (fragment) {
                    if (c < 0x80) {
                        length += c == '~' || c == '/' ? 2 : PointerScanner.admitted(c) ? 1 : 3;
                    } else if (c < 0x800) {
                        length += 6;
                    } else if (Character.isHighSurrogate(c)) {
                        length += 12;
                        i++;
                    } else {
                        length += 9;
                    }
                } else {
                    length += c == '~' || c == '/' ? 2 : 1;
                    if (Character.isHighSurrogate(c)) {
                        i++;
                    }
                }
            }
            if (length > limit) {
                return limit + 1;
            }
        }
        return length;
    }

    /** What {@link #spelledLength} answers where a token holds a surrogate that is not half of a pair. */
    static final long UNSPELLED = -1;

    /**
     * The length in code points of the text, or of the fragment, of {@code tokens}, counted as {@link #length} counts
     * it but to the end, or {@link #UNSPELLED} where a token holds a surrogate that is not half of a pair, which no form
     * spells. It reads each character of each token once, up to the first such surrogate, so that a caller's tokens are
     * looked at and counted in one pass.
     */
    static long spelledLength(CharSequence[] tokens, boolean fragment) {
        long length = 0;
        for (CharSequence token : tokens) {
            length++;
            int n = token.length();
            for (int i = 0; i < n; i++) {
                char c = PointerScanner.charAt(token, i);
                if (Character.isSurrogate(c)) {
                    if (Character.isLowSurrogate(c) || i + 1 == n
                            || !Character.isLowSurrogate(PointerScanner.charAt(token, i + 1))) {
                        return UNSPELLED;
                    }
                    i++;
                    length += fragment ? 12 : 1;
                } else if (fragment) {
                    length += c >= 0x800 ? 9 : c >= 0x80 ? 6 : c == '~' || c == '/' ? 2 : PointerScanner.admitted(c) ? 1 : 3;
                } else {
                    length += c == '~' || c == '/' ? 2 : 1;
                }
            }
        }
        return length;
    }

    /**
     * The characters a text's builder makes room for. For a long text they are its own length: a builder that doubled
     * its way there could pass what a {@code String} holds where the text does not. Any other text is spared the count.
     * A text longer than an int is given the most an int holds, which the JDK refuses as it does any such
     * {@code String}.
     */
    static int textCapacity(CharSequence[] tokens) {
        long length = tokens.length;
        for (CharSequence token : tokens) {
            length += token.length();
        }
        if (length < LONG_TEXT) {
            return tokens.length * 8;
        }
        for (CharSequence token : tokens) {
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c == '~' || c == '/') {
                    length++;
                }
            }
        }
        return (int) Math.min(length, Integer.MAX_VALUE);
    }

    static void appendText(StringBuilder destination, CharSequence[] tokens) {
        for (CharSequence token : tokens) {
            destination.append('/');
            int run = 0;
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c == '~' || c == '/') {
                    destination.append(token, run, i).append('~').append(c == '~' ? '0' : '1');
                    run = i + 1;
                }
            }
            destination.append(token, run, token.length());
        }
    }

    /** In a {@code long}: the tokens may share one {@code String}, so a small pointer's text may be past an int. */
    static long countText(CharSequence[] tokens) {
        long octets = 0;
        for (CharSequence token : tokens) {
            octets += 1 + Utf8.length(token);
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c == '~' || c == '/') {
                    octets++;
                }
            }
        }
        return octets;
    }

    /**
     * Writes the text in UTF-8 into {@code destination} from {@code offset}, and answers the index after it.
     *
     * @throws IndexOutOfBoundsException if {@code destination} is too short from {@code offset}, before anything is
     *         written
     */
    static int writeText(CharSequence[] tokens, byte[] destination, int offset) {
        if (!roomForAny(tokens, destination, offset, MAX_TEXT_OCTETS)) {
            Objects.checkFromIndexSize(offset, countText(tokens), destination.length);
        }
        int at = offset;
        for (CharSequence token : tokens) {
            destination[at++] = '/';
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c < 0x80) {
                    if (c == '~' || c == '/') {
                        destination[at++] = '~';
                        destination[at++] = (byte) (c == '~' ? '0' : '1');
                    } else {
                        destination[at++] = (byte) c;
                    }
                } else {
                    int codePoint = c;
                    if (Character.isHighSurrogate(c)) {
                        codePoint = Character.toCodePoint(c, PointerScanner.charAt(token, ++i));
                    }
                    at = writeUtf8(codePoint, destination, at);
                }
            }
        }
        return at;
    }

    /** The code point beyond ASCII in UTF-8 at {@code at}; the index after it. */
    private static int writeUtf8(int codePoint, byte[] destination, int at) {
        if (codePoint < 0x800) {
            destination[at++] = (byte) (0xC0 | codePoint >> 6);
        } else {
            if (codePoint < 0x10000) {
                destination[at++] = (byte) (0xE0 | codePoint >> 12);
            } else {
                destination[at++] = (byte) (0xF0 | codePoint >> 18);
                destination[at++] = (byte) (0x80 | codePoint >> 12 & 0x3F);
            }
            destination[at++] = (byte) (0x80 | codePoint >> 6 & 0x3F);
        }
        destination[at++] = (byte) (0x80 | codePoint & 0x3F);
        return at;
    }

    static long countFragment(CharSequence[] tokens) {
        return length(tokens, true, Long.MAX_VALUE - 1);
    }

    /**
     * Writes the fragment as ASCII octets into {@code destination} from {@code offset}, and answers the index after it.
     *
     * @throws IndexOutOfBoundsException if {@code destination} is too short from {@code offset}, before anything is
     *         written
     */
    static int writeFragment(CharSequence[] tokens, byte[] destination, int offset) {
        if (!roomForAny(tokens, destination, offset, MAX_FRAGMENT_OCTETS)) {
            Objects.checkFromIndexSize(offset, countFragment(tokens), destination.length);
        }
        return encodeFragment(tokens, destination, offset);
    }

    /** Into an array known to have room. */
    static int encodeFragment(CharSequence[] tokens, byte[] destination, int offset) {
        int at = offset;
        for (CharSequence token : tokens) {
            destination[at++] = '/';
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c < 0x80) {
                    if (c == '~' || c == '/') {
                        destination[at++] = '~';
                        destination[at++] = (byte) (c == '~' ? '0' : '1');
                    } else if (PointerScanner.admitted(c)) {
                        destination[at++] = (byte) c;
                    } else {
                        at = writePercent(c, destination, at);
                    }
                } else {
                    int codePoint = c;
                    if (Character.isHighSurrogate(c)) {
                        codePoint = Character.toCodePoint(c, PointerScanner.charAt(token, ++i));
                    }
                    at = writePercentUtf8(codePoint, destination, at);
                }
            }
        }
        return at;
    }

    /** The fragment appended as characters, as {@link #encodeFragment} writes it as octets. */
    static void appendFragment(StringBuilder destination, CharSequence[] tokens) {
        for (CharSequence token : tokens) {
            destination.append('/');
            int run = 0;
            for (int i = 0; i < token.length(); i++) {
                char c = PointerScanner.charAt(token, i);
                if (c < 0x80 && c != '~' && c != '/' && PointerScanner.admitted(c)) {
                    continue;
                }
                destination.append(token, run, i);
                if (c == '~' || c == '/') {
                    destination.append('~').append(c == '~' ? '0' : '1');
                } else if (c < 0x80) {
                    appendPercent(c, destination);
                } else {
                    int codePoint = c;
                    if (Character.isHighSurrogate(c)) {
                        codePoint = Character.toCodePoint(c, PointerScanner.charAt(token, ++i));
                    }
                    appendPercentUtf8(codePoint, destination);
                }
                run = i + 1;
            }
            destination.append(token, run, token.length());
        }
    }

    private static void appendPercentUtf8(int codePoint, StringBuilder destination) {
        if (codePoint < 0x800) {
            appendPercent(0xC0 | codePoint >> 6, destination);
        } else {
            if (codePoint < 0x10000) {
                appendPercent(0xE0 | codePoint >> 12, destination);
            } else {
                appendPercent(0xF0 | codePoint >> 18, destination);
                appendPercent(0x80 | codePoint >> 12 & 0x3F, destination);
            }
            appendPercent(0x80 | codePoint >> 6 & 0x3F, destination);
        }
        appendPercent(0x80 | codePoint & 0x3F, destination);
    }

    private static void appendPercent(int octet, StringBuilder destination) {
        destination.append('%').append((char) HEX[octet >> 4]).append((char) HEX[octet & 0xF]);
    }

    /** {@link #writeUtf8}'s octets, each percent-encoded. */
    private static int writePercentUtf8(int codePoint, byte[] destination, int at) {
        if (codePoint < 0x800) {
            at = writePercent(0xC0 | codePoint >> 6, destination, at);
        } else {
            if (codePoint < 0x10000) {
                at = writePercent(0xE0 | codePoint >> 12, destination, at);
            } else {
                at = writePercent(0xF0 | codePoint >> 18, destination, at);
                at = writePercent(0x80 | codePoint >> 12 & 0x3F, destination, at);
            }
            at = writePercent(0x80 | codePoint >> 6 & 0x3F, destination, at);
        }
        return writePercent(0x80 | codePoint & 0x3F, destination, at);
    }

    /**
     * Whether {@code destination} has room from {@code offset} for any text of these tokens' lengths, at
     * {@code perUnit} octets for each UTF-16 unit, so that a writer counts its octets only where it may not.
     */
    private static boolean roomForAny(CharSequence[] tokens, byte[] destination, int offset, int perUnit) {
        if (offset < 0 || offset > destination.length) {
            return false;
        }
        // Taken from the room and left once there is none: the sum over every token may be past a long, and one token's
        // octets alone past an int.
        long room = destination.length - offset;
        for (CharSequence token : tokens) {
            room -= 1 + (long) perUnit * token.length();
            if (room < 0) {
                return false;
            }
        }
        return true;
    }

    private static int writePercent(int octet, byte[] destination, int at) {
        destination[at] = '%';
        destination[at + 1] = HEX[octet >> 4];
        destination[at + 2] = HEX[octet & 0xF];
        return at + 3;
    }
}
