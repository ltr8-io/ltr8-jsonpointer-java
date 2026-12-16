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
 * {@link JsonPointerValue#pointer()}. A parser recognises it by identity and builds the pointer directly, so its
 * methods serve only a caller who calls them: building a pointer a token at a time copies its array at each.
 */
final class PointerValue implements JsonPointerValue<JsonPointer> {

    static final PointerValue INSTANCE = new PointerValue();

    private PointerValue() {
    }

    @Override
    public JsonPointer start() {
        return JsonPointer.EMPTY;
    }

    @Override
    public JsonPointer token(JsonPointer value, CharSequence token, int from, int to) {
        return (value == null ? JsonPointer.EMPTY : value).child(token.subSequence(from, to).toString());
    }
}
