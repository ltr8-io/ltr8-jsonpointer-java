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

import static io.ltr8.jsonpointer.JsonPointerFormat.FRAGMENT;
import static io.ltr8.jsonpointer.JsonPointerFormat.STANDARD;
import static io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason.ENCODING;
import static io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason.ESCAPE;
import static io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason.START;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.ltr8.jsonpointer.JsonPointerSyntaxException.Reason;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** The pointer's text, §3: what it reads to, and what it refuses with which reason and index. */
class TextParseTest {

    @Test
    void theEmptyTextIsTheEmptyPointer() {
        assertSame(JsonPointer.EMPTY, STANDARD.readJsonPointer(""));
        assertEquals(0, JsonPointer.EMPTY.size());
        assertEquals("", JsonPointer.EMPTY.text());
    }

    @Test
    void tokensMayBeEmpty() {
        assertEquals(List.of(""), STANDARD.readJsonPointer("/").tokens());
        assertEquals(List.of("", ""), STANDARD.readJsonPointer("//").tokens());
        assertEquals(List.of("a", "", "b", ""), STANDARD.readJsonPointer("/a//b/").tokens());
    }

    @Test
    void escapesAreReadLeftToRightSoTildeZeroOneIsTildeOne() {
        assertEquals(List.of("~1"), STANDARD.readJsonPointer("/~01").tokens());
        assertEquals(List.of("/0"), STANDARD.readJsonPointer("/~10").tokens());
        assertEquals(List.of("~/~"), STANDARD.readJsonPointer("/~0~1~0").tokens());
    }

    @Test
    void everyOtherCodePointStandsForItself() {
        assertEquals(List.of("\u0000\u001F\u007Fé€😀 #%?\\\"0-"),
                STANDARD.readJsonPointer("/\u0000\u001F\u007Fé€😀 #%?\\\"0-").tokens());
    }

    @Test
    void aNonEmptyTextNotBeginningWithASlashIsRefusedAtItsFirstCharacter() {
        assertRefused("a", START, 0);
        assertRefused("a/b", START, 0);
        assertRefused("#/a", START, 0);
        assertRefused(" /a", START, 0);
        assertRefused("~0", START, 0);
    }

    @Test
    void aTildeNotFollowedByZeroOrOneIsRefusedAtTheTilde() {
        assertRefused("/~", ESCAPE, 1);
        assertRefused("/a~", ESCAPE, 2);
        assertRefused("/~2", ESCAPE, 1);
        assertRefused("/~a", ESCAPE, 1);
        assertRefused("/~/", ESCAPE, 1);
        assertRefused("/~~0", ESCAPE, 1);
        assertRefused("/a/~0~", ESCAPE, 5);
        assertRefused("/~😀", ESCAPE, 1);
    }

    @Test
    void aLoneSurrogateIsRefusedAtItselfWhereverItIs() {
        assertRefused("/\uD800", ENCODING, 1);
        assertRefused("/\uDC00", ENCODING, 1);
        assertRefused("/\uD800a", ENCODING, 1);
        assertRefused("/\uDC00\uD800", ENCODING, 1);
        assertRefused("/😀\uDE00", ENCODING, 3);
        assertRefused("\uD800", ENCODING, 0);
    }

    @Test
    void theEncodingIsJudgedBeforeThePointer() {
        assertRefused("a\uD800", ENCODING, 1);
        assertRefused("/~x\uDC00", ENCODING, 3);
    }

    @Test
    void theFirstRefusalOfThePointerIsGiven() {
        assertRefused("a~", START, 0);
        assertRefused("/~x/~y", ESCAPE, 1);
    }

    @Test
    void aRangeIsReadInPlaceAndItsIndicesAreIntoTheBuffer() {
        String buffer = "ref=/a~1b/c;";
        JsonPointer ranged = STANDARD.readJsonPointer(buffer, 4, 11);
        assertEquals(List.of("a/b", "c"), ranged.tokens());
        assertEquals("/a~1b/c", ranged.text());
        assertEquals("/a", STANDARD.readJsonPointer("/a/b", 0, 2).text());
        assertEquals("/b", STANDARD.readJsonPointer("/a/b", 2, 4).text());
        assertSame(JsonPointer.EMPTY, STANDARD.readJsonPointer(buffer, 4, 4));
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> STANDARD.readJsonPointer("xx/a~2", 2, 6));
        assertEquals(ESCAPE, refused.reason());
        assertEquals(4, refused.index());
        assertThrows(IndexOutOfBoundsException.class, () -> STANDARD.readJsonPointer(buffer, 4, 13));
        assertThrows(IndexOutOfBoundsException.class, () -> STANDARD.isValid(buffer, 5, 4));
    }

    @Test
    void anEscapeTheRangeEndsWithinIsNotCompletedByTheBuffer() {
        byte[] octets = "/a~0".getBytes(StandardCharsets.US_ASCII);
        for (JsonPointerSyntaxException refused : List.of(
                assertThrows(JsonPointerSyntaxException.class, () -> STANDARD.readJsonPointer("/a~0", 0, 3)),
                assertThrows(JsonPointerSyntaxException.class, () -> STANDARD.readJsonPointer(octets, 0, 3)),
                assertThrows(JsonPointerSyntaxException.class, () -> FRAGMENT.readJsonPointer("/a~0", 0, 3)),
                assertThrows(JsonPointerSyntaxException.class, () -> FRAGMENT.readJsonPointer(octets, 0, 3)))) {
            assertEquals(ESCAPE, refused.reason());
            assertEquals(2, refused.index());
        }
    }

    @Test
    void anyCharSequenceIsRead() {
        assertEquals(JsonPointer.of("a/b", "c"), STANDARD.readJsonPointer(new StringBuilder("/a~1b/c")));
        assertEquals(JsonPointer.of("x"), STANDARD.readJsonPointer(java.nio.CharBuffer.wrap("/x")));
    }

    @Test
    void tryParseAndIsValidAgreeWithParse() {
        assertEquals(Optional.of(JsonPointer.of("a")), STANDARD.tryReadJsonPointer("/a"));
        assertEquals(Optional.empty(), STANDARD.tryReadJsonPointer("/~"));
        assertTrue(STANDARD.isValid("/a~0"));
        assertFalse(STANDARD.isValid("a"));
        assertTrue(STANDARD.isValid(""));
    }

    @Test
    void octetsAreReadAsUtf8InPlace() {
        byte[] text = "ref=/é/€~0/😀;".getBytes(StandardCharsets.UTF_8);
        JsonPointer pointer = STANDARD.readJsonPointer(text, 4, text.length - 1);
        assertEquals(List.of("é", "€~", "😀"), pointer.tokens());
        assertEquals("/é/€~0/😀", pointer.text());
        assertTrue(STANDARD.isValid(text, 4, text.length - 1));
        assertEquals(Optional.empty(), STANDARD.tryReadJsonPointer(text, 0, text.length));
    }

    @Test
    void octetsThatAreNotUtf8AreRefusedAtTheFirstOctetOfTheSequence() {
        assertOctetsRefused(new byte[] {'/', (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', 'a', (byte) 0xC0, (byte) 0x80}, ENCODING, 2);
        assertOctetsRefused(new byte[] {'/', (byte) 0xC1, (byte) 0xBF}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xE0, (byte) 0x80, (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xED, (byte) 0xA0, (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xF0, (byte) 0x80, (byte) 0x80, (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xF4, (byte) 0x90, (byte) 0x80, (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xF5, (byte) 0x80, (byte) 0x80, (byte) 0x80}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xE2, (byte) 0x82}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xE2, 'a', 'b'}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xC3, (byte) 0xC3}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', (byte) 0xE2, (byte) 0x82, (byte) 0xC3}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'a', (byte) 0xFF}, ENCODING, 1);
        assertOctetsRefused(new byte[] {'/', '~', '2'}, ESCAPE, 1);
        assertOctetsRefused(new byte[] {(byte) 0xC3, (byte) 0xA9}, START, 0);
    }

    @Test
    void theRefusalOverOctetsCountsOctets() {
        byte[] text = "/€~".getBytes(StandardCharsets.UTF_8);
        assertOctetsRefused(text, ESCAPE, 4);
    }

    @Test
    void eachReasonsMessageSaysWhatWasExpectedAndWhere() {
        assertEquals("expected '/' at index 2", message(() -> STANDARD.readJsonPointer("xxa/b/c", 2, 5)));
        assertEquals("expected '0' or '1' after '~' at index 4", message(() -> STANDARD.readJsonPointer("xx/a~2/c", 2, 6)));
        assertEquals("expected a Unicode character at index 3",
                message(() -> STANDARD.readJsonPointer("xx/\uD800\uDC00", 2, 4)));
        assertEquals("expected two hexadecimal digits after '%' at index 4",
                message(() -> FRAGMENT.readJsonPointer("xx/a%41/c", 2, 6)));
        assertEquals("expected a character of a URI fragment at index 2",
                message(() -> FRAGMENT.readJsonPointer("xx#/a/c", 2, 5)));
        byte[] octets = "xxa/b/c".getBytes(StandardCharsets.US_ASCII);
        assertEquals("expected '/' at index 2", message(() -> STANDARD.readJsonPointer(octets, 2, 5)));
    }

    private static String message(Executable parse) {
        return assertThrows(JsonPointerSyntaxException.class, parse).getMessage();
    }

    private static void assertRefused(String text, Reason reason, int index) {
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> STANDARD.readJsonPointer(text));
        assertEquals(reason, refused.reason(), text);
        assertEquals(index, refused.index(), text);
        assertFalse(STANDARD.isValid(text));
        refused = assertThrows(JsonPointerSyntaxException.class, () -> STANDARD.readJsonPointer(new StringBuilder(text)));
        assertEquals(reason, refused.reason(), text);
        assertEquals(index, refused.index(), text);
    }

    private static void assertOctetsRefused(byte[] text, Reason reason, int index) {
        JsonPointerSyntaxException refused = assertThrows(JsonPointerSyntaxException.class,
                () -> STANDARD.readJsonPointer(text, 0, text.length));
        assertEquals(reason, refused.reason());
        assertEquals(index, refused.index());
        assertFalse(STANDARD.isValid(text, 0, text.length));
    }
}
