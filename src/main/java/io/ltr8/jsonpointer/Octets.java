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

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Octets read as text, each the character of its value, so that an index into it is an index into the array. A
 * view, made for a caller's function: what it returns from {@code toString} and {@code subSequence} is a copy.
 */
final class Octets implements CharSequence {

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
