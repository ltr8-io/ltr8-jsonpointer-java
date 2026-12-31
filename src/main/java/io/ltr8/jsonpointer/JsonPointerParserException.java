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

/**
 * A refusal of a text by a read or a write, of one of two kinds: a {@link JsonPointerSyntaxException}, where the text
 * is no JSON Pointer in the form read, or a {@link JsonPointerConstraintException}, where its length is not one the
 * format takes. A read of a format refuses with one of them by default, and so does a write: a write of a pointer or
 * of tokens for its length alone, and a write of a {@code String} for either. A caller may catch this and switch over
 * the kind, with no {@code default}, or catch {@code IllegalArgumentException}:
 *
 * <pre>{@code
 * try {
 *     JsonPointerFormat.STANDARD.readJsonPointer(text);
 * } catch (JsonPointerParserException e) {
 *     switch (e) {
 *         case JsonPointerSyntaxException syntax -> fixTheText(syntax.reason(), syntax.index());
 *         case JsonPointerConstraintException length -> moveTheOption(length.constraint(), length.bound());
 *     }
 * }
 * }</pre>
 *
 * <p>A new kind, a new permitted subtype, is a change a caller sees: it breaks a switch with no {@code default}.
 *
 * <p>Refusals are not meant to be serialized; no serialized form is kept between versions.
 */
public sealed abstract class JsonPointerParserException extends IllegalArgumentException
        permits JsonPointerSyntaxException, JsonPointerConstraintException {

    JsonPointerParserException(String message) {
        super(message);
    }
}
