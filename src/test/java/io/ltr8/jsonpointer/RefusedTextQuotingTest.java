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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.unicode.units.Quote;
import java.nio.CharBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/**
 * A refusal's message holds nothing of the text but quotations by ltr8-unicode-units' {@link Quote#of}, each 40 code
 * points at most, by every path: the text's and the octets', the pointer's and the fragment's, a refusal of the syntax
 * and of the length.
 */
class RefusedTextQuotingTest {

    /**
     * Controls (U+0007, U+0085), a format character in the Basic Multilingual Plane (U+200B) and beyond it (U+E0001),
     * the separators, a lone high and a lone low surrogate, and the Hangul fillers, which are default ignorable: each
     * escaped. U+00E9 is written as it is.
     */
    private static final String MIXED = "\u0007\u0085​󠀁  \uD800ᅟㅤﾠ"
            + "\uDC00é";

    private static final String QUOTED = "\"\\u0007\\u0085\\u200B\\u{E0001}\\u2028\\u2029\\uD800\\u115F\\u3164"
            + "\\uFFA0\\uDC00é\"";

    @Test
    void aRefusedTextIsQuotedByTheUnitsQuotation() {
        assertEquals(QUOTED, Quote.of(MIXED));
        List<String> messages = List.of(
                syntax(() -> JsonPointer.parse(MIXED)),
                syntax(() -> JsonPointer.parse(new StringBuilder(MIXED))),
                syntax(() -> JsonPointer.parse("/x" + MIXED + "y", 2, 2 + MIXED.length())),
                syntax(() -> JsonPointer.parseFragment(MIXED)),
                length(() -> JsonPointer.parser().maxLength(2).build().parse(MIXED)));
        for (String message : messages) {
            assertTrue(message.contains(QUOTED), message);
        }
    }

    @Test
    void octetsAreQuotedAsTheTextUtf8DecodesThemTo() {
        byte[] accented = "/aé~2".getBytes(StandardCharsets.UTF_8);
        assertEquals("expected '0' or '1' after '~' at index 4 in \"/aé~2\"",
                syntax(() -> JsonPointer.parse(accented, 0, accented.length)));
        assertEquals("expected a character of a URI fragment at index 2 in \"/aé~2\"",
                syntax(() -> JsonPointer.parseFragment(accented, 0, accented.length)));
        assertEquals("\"/aé~2\" is longer than maxLength, 2 UTF-8 bytes",
                length(() -> JsonPointer.parser().maxLength(2).build().parse(accented, 0, accented.length)));
        // E2 82 is a character cut short, one maximal subpart and one U+FFFD; 80 80 is two.
        byte[] cut = {'/', 'a', (byte) 0xE2, (byte) 0x82, '/', (byte) 0x80, (byte) 0x80};
        assertEquals("expected a Unicode character at index 2 in \"/a�/��\"",
                syntax(() -> JsonPointer.parse(cut, 0, cut.length)));
        byte[] inBuffer = {'x', '/', (byte) 0xC3, (byte) 0xA9, (byte) 0xC3, 'y'};
        assertEquals("expected a Unicode character at index 4 in \"/é�\"",
                syntax(() -> JsonPointer.parse(inBuffer, 1, 5)));
    }

    /**
     * Each text is refused after its 40th code point, where its characters are of none of the first 40 and of no
     * message's own words: the message names none of them.
     */
    @Test
    void aMessageHoldsNothingOfTheTextBeyondTheQuotation() {
        String text = "/" + "a".repeat(44) + "~QZ#";
        String fragment = "/" + "a".repeat(44) + "%QZ#";
        byte[] octets = text.getBytes(StandardCharsets.US_ASCII);
        byte[] ill = ("/" + "a".repeat(44) + "éQZ#").getBytes(StandardCharsets.ISO_8859_1);
        JsonPointerParser short10 = JsonPointer.parser().maxLength(10).build();
        List<String> messages = new ArrayList<>();
        for (Executable parse : List.<Executable>of(
                () -> JsonPointer.parse(text),
                () -> JsonPointer.parse(new StringBuilder(text)),
                () -> JsonPointer.parse(CharBuffer.wrap(text)),
                () -> JsonPointer.parse("x" + text, 1, 1 + text.length()),
                () -> JsonPointer.parse(octets, 0, octets.length),
                () -> JsonPointer.parse(ill, 0, ill.length),
                () -> JsonPointer.parse(text, null, (value, token, from, to) -> value, JsonPointerRefusal.throwing()),
                () -> JsonPointer.parseFragment(fragment),
                () -> JsonPointer.parseFragment(octets, 0, octets.length),
                () -> short10.parse(text),
                () -> short10.parse(octets, 0, octets.length))) {
            messages.add(assertThrows(IllegalArgumentException.class, parse).getMessage());
        }
        for (String message : messages) {
            assertTrue(message.chars().noneMatch(c -> c == 'Q' || c == 'Z' || c == '#'), message);
            assertTrue(message.contains("\"/" + "a".repeat(39) + "...\""), message);
        }
    }

    @Test
    void aLongRefusedTextIsQuotedToItsBound() {
        String message = length(() -> JsonPointer.parse("\u0007" + "a".repeat(1 << 20)));
        assertEquals("\"\\u0007" + "a".repeat(39) + "...\" is longer than maxLength, 1024 UTF-8 bytes", message);
    }

    private static String syntax(Executable parse) {
        return assertThrows(JsonPointerSyntaxException.class, parse).getMessage();
    }

    private static String length(Executable parse) {
        return assertThrows(JsonPointerConstraintException.class, parse).getMessage();
    }
}
