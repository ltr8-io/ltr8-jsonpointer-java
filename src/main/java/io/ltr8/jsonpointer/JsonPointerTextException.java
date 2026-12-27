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
 * Thrown by a write of a {@link JsonPointerFormat}, through its write refusal's {@code unwritable} by default, when the
 * form has no text for the value: a caller's token that holds a surrogate that is not half of a pair, which no form of
 * a JSON Pointer spells and no read hands a value function. {@link #reason()} says what is wrong with the value. The
 * message says it too, and holds nothing of the value, which may be personal data; it is for reading, and may change.
 * It is not meant to be serialized, and no serialized form is kept between versions.
 */
public final class JsonPointerTextException extends IllegalArgumentException {

    /**
     * What the form cannot spell. A minor version may add a reason; a caller that matches every reason keeps a
     * default arm.
     */
    public enum Reason {

        /** A token holds a surrogate that is not half of a pair, which is no character and has no UTF-8. */
        LONE_SURROGATE
    }

    private final Reason reason;

    JsonPointerTextException(Reason reason) {
        super(switch (reason) {
            case LONE_SURROGATE -> "the value has no JSON Pointer text: a token holds a surrogate that is not half of a "
                    + "pair";
        });
        this.reason = reason;
    }

    /** What the form cannot spell. */
    public Reason reason() {
        return reason;
    }
}
