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

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;

/** The value: its tokens, equality, parent and child, and its two forms written by the widest formats. */
class ValueTest {

    private static final JsonPointerFormat TEXT_READ = JsonPointerFormat.STANDARD;
    private static final JsonPointerFormat FRAGMENT_READ = JsonPointerFormat.FRAGMENT;

    /** Formats of no bound a test reaches, so that a long pointer is written as it is. */
    private static final JsonPointerFormat TEXT = JsonPointerFormat.builder().maxLength(8_192).build();
    private static final JsonPointerFormat FRAGMENT = JsonPointerFormat.builder()
            .form(JsonPointerFormat.Form.FRAGMENT).maxLength(65_536).build();

    @Test
    void aPointerIsEqualByItsTokensWhateverItWasReadFrom() {
        JsonPointer pointer = JsonPointer.of("a/b", "~", "");
        assertEquals(pointer, TEXT_READ.readJsonPointer("/a~1b/~0/"));
        assertEquals(pointer, FRAGMENT_READ.readJsonPointer("/a~1b/%7E0/"));
        assertEquals(pointer.hashCode(), TEXT_READ.readJsonPointer("/a~1b/~0/").hashCode());
        assertNotEquals(JsonPointer.of("a"), JsonPointer.of("a", ""));
        assertNotEquals(JsonPointer.EMPTY, JsonPointer.of(""));
        assertNotEquals(JsonPointer.of("a"), JsonPointer.of("b"));
        assertNotEquals(JsonPointer.of("a", "b"), JsonPointer.of("b", "a"));
        assertNotEquals(TEXT_READ.readJsonPointer("/a/b"), TEXT_READ.readJsonPointer("/a~1b"));
    }

    /**
     * The pointer of no tokens is one value however it was made: read whole, read from a range or from octets, in
     * either form, it equals {@link JsonPointer#EMPTY} both ways and hashes as it does.
     */
    @Test
    void anEmptyPointerReadAnyWayIsTheEmptyPointer() {
        List<JsonPointer> empty = List.of(TEXT_READ.readJsonPointer(""), TEXT_READ.readJsonPointer("x", 1, 1),
                TEXT_READ.readJsonPointer(new StringBuilder("ab"), 1, 1), TEXT_READ.readJsonPointer(new byte[] {'x'}, 1, 1),
                TEXT_READ.readJsonPointer(new byte[0], 0, 0), FRAGMENT_READ.readJsonPointer(""),
                FRAGMENT_READ.readJsonPointer("#", 1, 1), FRAGMENT_READ.readJsonPointer(new byte[] {'#'}, 1, 1),
                JsonPointer.of(), JsonPointer.of(List.of()), JsonPointer.of("a").parent(),
                TEXT_READ.tryReadJsonPointer("x", 1, 1).orElseThrow());
        for (JsonPointer pointer : empty) {
            assertEquals(JsonPointer.EMPTY, pointer);
            assertEquals(pointer, JsonPointer.EMPTY);
            assertEquals(JsonPointer.EMPTY.hashCode(), pointer.hashCode());
            assertEquals(0, pointer.size());
        }
    }

    @Test
    void theTokensAreHeldNotShared() {
        String[] tokens = {"a", "b"};
        JsonPointer pointer = JsonPointer.of(tokens);
        tokens[0] = "x";
        assertEquals("a", pointer.token(0));
        List<String> list = new ArrayList<>(List.of("a"));
        JsonPointer fromList = JsonPointer.of(list);
        list.set(0, "x");
        assertEquals(List.of("a"), fromList.tokens());
        assertThrows(UnsupportedOperationException.class, () -> pointer.tokens().set(0, "y"));
    }

    @Test
    void theTokensAreCountedAndReachedByIndex() {
        JsonPointer pointer = TEXT_READ.readJsonPointer("/a/b/c");
        assertEquals(3, pointer.size());
        assertEquals("b", pointer.token(1));
        assertThrows(IndexOutOfBoundsException.class, () -> pointer.token(3));
        assertThrows(IndexOutOfBoundsException.class, () -> pointer.token(-1));
    }

    @Test
    void aTokenMustBeAStringOfCodePoints() {
        assertThrows(IllegalArgumentException.class, () -> JsonPointer.of("a\uD800"));
        assertThrows(IllegalArgumentException.class, () -> JsonPointer.of("\uDC00"));
        assertThrows(IllegalArgumentException.class, () -> JsonPointer.EMPTY.child("\uD800"));
        assertThrows(NullPointerException.class, () -> JsonPointer.of("a", null));
        assertEquals(1, JsonPointer.of("😀").size());
    }

    @Test
    void theParentDropsTheLastTokenAndTheChildAddsOne() {
        JsonPointer pointer = TEXT_READ.readJsonPointer("/a/b");
        assertEquals(JsonPointer.of("a"), pointer.parent());
        assertSame(JsonPointer.EMPTY, pointer.parent().parent());
        assertThrows(IllegalStateException.class, JsonPointer.EMPTY::parent);
        assertEquals(TEXT_READ.readJsonPointer("/a/b/c~1d"), pointer.child("c/d"));
        assertEquals("/a/b", pointer.text());
        assertEquals(JsonPointer.of(""), JsonPointer.EMPTY.child(""));
    }

    @Test
    void theTextEscapesTildeBeforeSlash() {
        assertEquals("/~01", JsonPointer.of("~1").text());
        assertEquals("/~10", JsonPointer.of("/0").text());
        assertEquals("/~0~1", JsonPointer.of("~/").text());
        assertEquals("/~0~1", JsonPointer.of("~/").toString());
    }

    @Test
    void aWholeStringParsedIsHeldAsTheText() {
        String text = "/a/b";
        assertSame(text, TEXT_READ.readJsonPointer(text).text());
    }

    @Test
    void theTextIsWrittenIntoTheCallersArrayAsUtf8() {
        JsonPointer pointer = JsonPointer.of("a/b", "é€😀", "~");
        byte[] expected = pointer.text().getBytes(StandardCharsets.UTF_8);
        assertEquals(expected.length, pointer.textOctets());
        byte[] out = new byte[expected.length + 4];
        assertEquals(2 + expected.length, TEXT.write(out, 2, pointer));
        assertArrayEquals(expected, Arrays.copyOfRange(out, 2, 2 + expected.length));
    }

    @Test
    void theFragmentIsWrittenIntoTheCallersArrayAsAscii() {
        JsonPointer pointer = JsonPointer.of("a b", "é", "~/");
        assertEquals("/a%20b/%C3%A9/~0~1", pointer.fragment());
        byte[] out = new byte[pointer.fragmentOctets() + 1];
        assertEquals(out.length, FRAGMENT.write(out, 1, pointer));
        assertEquals(pointer.fragment(), new String(out, 1, out.length - 1, StandardCharsets.US_ASCII));
    }

    @Test
    void aWriterRefusesAnArrayTooShortBeforeWritingAnything() {
        // A writer counts its octets only where the array might be short of the most the tokens' lengths allow. The euro
        // sign is written in the most octets a UTF-16 unit can be, and empty tokens in their separators alone, so a
        // most that is too low for either would let a writer begin in an array it cannot finish in.
        for (JsonPointer pointer : List.of(JsonPointer.of("a"), JsonPointer.of("abc"), JsonPointer.of("~"),
                JsonPointer.of("%"), JsonPointer.of("é"), JsonPointer.of("€"), JsonPointer.of("😀"),
                JsonPointer.of("", "", ""), JsonPointer.of("€", "", "a~", "😀%"))) {
            assertRefusesEveryShorterArray(pointer, (out, at) -> TEXT.write(out, at, pointer), pointer.textOctets());
            assertRefusesEveryShorterArray(pointer, (out, at) -> FRAGMENT.write(out, at, pointer),
                    pointer.fragmentOctets());
        }
    }

    private static void assertRefusesEveryShorterArray(JsonPointer pointer, BiFunction<byte[], Integer, Integer> writer,
            int octets) {
        for (int offset = 0; offset < 3; offset++) {
            for (int room = 0; room < octets; room++) {
                byte[] out = new byte[offset + room];
                int at = offset;
                assertThrows(IndexOutOfBoundsException.class, () -> writer.apply(out, at),
                        () -> pointer + " into " + out.length + " octets from " + at);
                assertArrayEquals(new byte[out.length], out,
                        () -> pointer + " into " + out.length + " octets from " + at);
            }
            assertEquals(offset + octets, writer.apply(new byte[offset + octets], offset));
        }
    }

    /**
     * A format refuses these for their length before a writer is reached, so the writers beneath it are asked
     * directly: a pointer of any length is still counted and written by them, for {@code text()} and
     * {@code fragment()}.
     */
    @Test
    void aTextPastAnIntIsNeverMiscountedNorBegun() {
        // 4,297,065,814 octets, which an int counts as 2,098,518: fewer than the array holds.
        JsonPointer pointer = sharing("€", 1366);
        byte[] out = new byte[2_098_534];
        assertThrows(ArithmeticException.class, pointer::textOctets);
        assertThrows(IndexOutOfBoundsException.class, () -> PointerText.writeText(pointer.tokens, out, 0));
        assertThrows(JsonPointerConstraintException.class, () -> TEXT.write(out, 0, pointer));
        assertArrayEquals(new byte[out.length], out);
    }

    @Test
    void aFragmentPastAnIntIsNeverMiscountedNorBegun() {
        // 4,303,356,360 octets, which an int counts as 8,389,064: fewer than the array holds.
        JsonPointer pointer = sharing("€", 456);
        byte[] out = new byte[8_389_080];
        assertThrows(ArithmeticException.class, pointer::fragmentOctets);
        assertThrows(ArithmeticException.class, pointer::fragment);
        assertThrows(IndexOutOfBoundsException.class, () -> PointerText.writeFragment(pointer.tokens, out, 0));
        assertThrows(JsonPointerConstraintException.class, () -> FRAGMENT.write(out, 0, pointer));
        assertArrayEquals(new byte[out.length], out);
    }

    @Test
    void aTokenWhoseFragmentIsPastAnIntIsNeverBegun() {
        // 9 octets a character of a token this long is 2,147,483,655, which an int holds as less than none.
        JsonPointer pointer = JsonPointer.of("a".repeat(238_609_295));
        byte[] out = new byte[64];
        assertThrows(IndexOutOfBoundsException.class, () -> PointerText.writeFragment(pointer.tokens, out, 0));
        assertArrayEquals(new byte[out.length], out);
    }

    @Test
    void aLongTextIsMadeInABuilderOfItsOwnLength() {
        // By the number of tokens these would be 512 and 16,384, and 2^28 tokens, too many for a test, past an int.
        assertEquals((64 << 20) + 64, sharing("a", 64).textCapacity());
        assertEquals((128 << 20) + 64, sharing("~", 64).textCapacity());
        assertEquals(Integer.MAX_VALUE, sharing("a", 2048).textCapacity());
        assertEquals(16, JsonPointer.of("a", "b").textCapacity());
    }

    /** A pointer whose tokens are one {@code String} of 2^20 characters, so that only what it writes is large. */
    private static JsonPointer sharing(String character, int tokens) {
        return JsonPointer.of(Collections.nCopies(tokens, character.repeat(1 << 20)));
    }

    @Test
    void theTextIsAppendedToABuilder() {
        StringBuilder out = new StringBuilder("ref=");
        TEXT.write(out, JsonPointer.of("a/b", "", "~"));
        assertEquals("ref=/a~1b//~0", out.toString());
    }
}
