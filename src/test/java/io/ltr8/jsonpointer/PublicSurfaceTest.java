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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.lang.module.ModuleDescriptor;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** The public surface is exactly the one the project settled, so that nothing is added to it unnoticed. */
class PublicSurfaceTest {

    @Test
    void theOnlyPublicTypesAreTheSettled() throws Exception {
        Path root = Path.of(JsonPointer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        String packageName = JsonPointer.class.getPackageName();
        Path dir = root.resolve(packageName.replace('.', '/'));
        Set<String> exported = new TreeSet<>();
        try (Stream<Path> files = Files.list(dir)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String name = file.getFileName().toString();
                if (!name.endsWith(".class") || name.equals("package-info.class")) {
                    continue;
                }
                String binary = packageName + "." + name.substring(0, name.length() - ".class".length());
                Class<?> type = Class.forName(binary);
                if (accessible(type)) {
                    exported.add(binary.substring(packageName.length() + 1));
                }
            }
        }
        assertEquals(Set.of("JsonPointer", "JsonPointerParserException", "JsonPointerSyntaxException",
                "JsonPointerSyntaxException$Reason",
                "JsonPointerConstraintException", "JsonPointerConstraintException$Constraint", "JsonPointerParser",
                "JsonPointerParser$Builder", "JsonPointerValue", "JsonPointerValue$TokenFunction", "JsonPointerRefusal",
                "JsonPointerRefusal$SyntaxFunction", "JsonPointerRefusal$LengthFunction", "JsonPointerFormat",
                "JsonPointerFormat$Builder", "JsonPointerFormat$Form", "ReadRefusal", "WriteRefusal"), exported);
    }

    @Test
    void thePointerHasExactlyTheSettledMembers() {
        assertEquals(Set.of("field EMPTY", "of(String[])", "of(List)", "parser()", "fragmentParser()",
                "parse(CharSequence)", "parse(CharSequence,int,int)", "tryParse(CharSequence)",
                "tryParse(CharSequence,int,int)", "isValid(CharSequence)", "isValid(CharSequence,int,int)",
                "parse(byte[],int,int)", "tryParse(byte[],int,int)", "isValid(byte[],int,int)",
                "parseFragment(CharSequence)", "parseFragment(CharSequence,int,int)",
                "tryParseFragment(CharSequence)", "tryParseFragment(CharSequence,int,int)",
                "isValidFragment(CharSequence)", "isValidFragment(CharSequence,int,int)",
                "parseFragment(byte[],int,int)", "tryParseFragment(byte[],int,int)",
                "isValidFragment(byte[],int,int)",
                "isArrayIndex(CharSequence)", "isArrayIndex(CharSequence,int,int)", "arrayIndex(CharSequence)",
                "arrayIndex(CharSequence,int,int)", "isAfterLast(CharSequence)", "isAfterLast(CharSequence,int,int)",
                "size()", "token(int)", "tokens()", "parent()", "child(String)", "text()",
                "writeText(StringBuilder)", "textOctets()", "writeText(byte[],int)", "fragment()",
                "fragmentOctets()", "writeFragment(byte[],int)", "equals(Object)", "hashCode()", "toString()"),
                publicMembers(JsonPointer.class));
    }

    @Test
    void aParserHasTheReadsOfItsFormAndItsBuilderTheTwoLengthsAndTheFunctions() {
        assertEquals(Set.of("parse(CharSequence)", "parse(CharSequence,int,int)", "parse(byte[],int,int)",
                "parse(CharSequence,Object)", "parse(CharSequence,int,int,Object)", "parse(byte[],int,int,Object)",
                "tryParse(CharSequence)", "tryParse(CharSequence,int,int)", "tryParse(byte[],int,int)",
                "isValid(CharSequence)", "isValid(CharSequence,int,int)", "isValid(byte[],int,int)"),
                publicMembers(JsonPointerParser.class));
        assertEquals(Set.of("maxLength(int)", "minLength(int)", "reading(JsonPointerValue,JsonPointerRefusal)",
                "build()"), publicMembers(JsonPointerParser.Builder.class));
    }

    /**
     * The builder is the one place the two functions are given: no read takes one, and no reader binds them, so a
     * parser is bound once and a call captures nothing.
     */
    @Test
    void noReadTakesAFunctionAndNoReaderBindsThem() {
        for (Class<?> type : List.of(JsonPointer.class, JsonPointerParser.class)) {
            for (Method method : type.getDeclaredMethods()) {
                if (Modifier.isPublic(method.getModifiers())) {
                    for (Class<?> parameter : method.getParameterTypes()) {
                        assertFalse(parameter == JsonPointerValue.class || parameter == JsonPointerRefusal.class,
                                method::toString);
                    }
                }
            }
        }
        assertThrows(ClassNotFoundException.class, () -> Class.forName("io.ltr8.jsonpointer.JsonPointerReader"));
    }

    @Test
    void theFunctionsAreAFoldOverTokensFromAStartAndARefusal() {
        assertEquals(Set.of("start()", "token(Object,CharSequence,int,int)", "of(Supplier,TokenFunction)",
                "pointer()"), publicMembers(JsonPointerValue.class));
        assertFalse(JsonPointerValue.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : JsonPointerValue.class.getDeclaredMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
        assertEquals(Set.of("token(Object,CharSequence,int,int)"),
                publicMembers(JsonPointerValue.TokenFunction.class));
        assertTrue(JsonPointerValue.TokenFunction.class.isAnnotationPresent(FunctionalInterface.class));
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)",
                "length(CharSequence,int,int,Constraint,int)", "of(SyntaxFunction,LengthFunction)", "throwing()"),
                publicMembers(JsonPointerRefusal.class));
        assertFalse(JsonPointerRefusal.class.isAnnotationPresent(FunctionalInterface.class));
        for (Method method : JsonPointerRefusal.class.getDeclaredMethods()) {
            assertFalse(method.isDefault(), method::toString);
        }
        assertEquals(Set.of("syntax(CharSequence,int,int,Reason,int)"),
                publicMembers(JsonPointerRefusal.SyntaxFunction.class));
        assertEquals(Set.of("length(CharSequence,int,int,Constraint,int)"),
                publicMembers(JsonPointerRefusal.LengthFunction.class));
        assertTrue(JsonPointerRefusal.SyntaxFunction.class.isAnnotationPresent(FunctionalInterface.class));
        assertTrue(JsonPointerRefusal.LengthFunction.class.isAnnotationPresent(FunctionalInterface.class));
    }

    @Test
    void theExceptionsHaveExactlyTheSettledMembers() {
        assertEquals(Set.of(), publicMembers(JsonPointerParserException.class));
        assertEquals(IllegalArgumentException.class, JsonPointerParserException.class.getSuperclass());
        assertEquals(Set.of("reason()", "index()"), publicMembers(JsonPointerSyntaxException.class));
        assertEquals(JsonPointerParserException.class, JsonPointerSyntaxException.class.getSuperclass());
        assertEquals(Set.of("constraint()", "bound()"), publicMembers(JsonPointerConstraintException.class));
        assertEquals(JsonPointerParserException.class, JsonPointerConstraintException.class.getSuperclass());
        assertEquals(List.of(JsonPointerConstraintException.Constraint.MIN_LENGTH,
                JsonPointerConstraintException.Constraint.MAX_LENGTH),
                List.of(JsonPointerConstraintException.Constraint.values()));
    }

    @Test
    void theReasonsAreTheFiveCodesInLayerOrder() {
        assertEquals(List.of(JsonPointerSyntaxException.Reason.CHARACTER, JsonPointerSyntaxException.Reason.PERCENT,
                JsonPointerSyntaxException.Reason.ENCODING, JsonPointerSyntaxException.Reason.START,
                JsonPointerSyntaxException.Reason.ESCAPE), List.of(JsonPointerSyntaxException.Reason.values()));
    }

    /**
     * The base is sealed over the two kinds, so a switch over it needs no default; this one compiles only while they are
     * the kinds it permits.
     */
    @Test
    void theBaseIsSealedOverTheTwoKinds() {
        assertTrue(JsonPointerParserException.class.isSealed());
        assertTrue(Modifier.isAbstract(JsonPointerParserException.class.getModifiers()));
        assertEquals(List.of(JsonPointerSyntaxException.class, JsonPointerConstraintException.class),
                List.of(JsonPointerParserException.class.getPermittedSubclasses()));
        assertEquals("syntax", kind(assertThrows(JsonPointerParserException.class, () -> JsonPointer.parse("a"))));
        assertEquals("constraint", kind(assertThrows(JsonPointerParserException.class,
                () -> JsonPointer.parser().maxLength(0).build().parse("/a"))));
    }

    private static String kind(JsonPointerParserException refused) {
        return switch (refused) {
            case JsonPointerSyntaxException syntax -> "syntax";
            case JsonPointerConstraintException constraint -> "constraint";
        };
    }

    private static final List<Class<?>> CLASSES = List.of(JsonPointer.class, JsonPointerSyntaxException.class,
            JsonPointerConstraintException.class, JsonPointerParser.class,
            JsonPointerParser.Builder.class);

    @Test
    void nothingButThePointerItselfCanBeMadeOutsideThePackage() {
        for (Class<?> type : Stream.concat(CLASSES.stream(), Stream.of(JsonPointerParserException.class)).toList()) {
            for (Constructor<?> constructor : type.getDeclaredConstructors()) {
                assertFalse(Modifier.isPublic(constructor.getModifiers()) || Modifier.isProtected(
                        constructor.getModifiers()), constructor::toString);
            }
        }
    }

    @Test
    void thePublicClassesAreFinal() {
        for (Class<?> type : CLASSES) {
            assertTrue(Modifier.isFinal(type.getModifiers()), type::toString);
        }
    }

    @Test
    void theModuleExportsTheOnePackageAndRequiresTheBaseAndUnicodeUnitsAlone() throws Exception {
        Path root = Path.of(JsonPointer.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ModuleDescriptor module;
        try (InputStream in = Files.newInputStream(root.resolve("module-info.class"))) {
            module = ModuleDescriptor.read(in);
        }
        assertEquals("io.ltr8.jsonpointer " + Set.of("io.ltr8.jsonpointer"), module.name() + " "
                + module.exports().stream().map(ModuleDescriptor.Exports::source).collect(Collectors.toSet()));
        assertEquals(Set.of("java.base", "io.ltr8.unicode.units"), module.requires().stream()
                .map(ModuleDescriptor.Requires::name).collect(Collectors.toSet()));
        // No type of ltr8-unicode-units is in this surface, so a caller is not handed the module.
        assertTrue(module.requires().stream().noneMatch(r -> r.modifiers().contains(ModuleDescriptor.Requires.Modifier
                .TRANSITIVE)));
    }

    /** Public, and public all the way out, so that code outside the package can name it. */
    private static boolean accessible(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getEnclosingClass()) {
            if (!Modifier.isPublic(c.getModifiers())) {
                return false;
            }
        }
        return true;
    }

    /** The public members {@code type} declares, constructors and fields included, as name and parameter types. */
    private static Set<String> publicMembers(Class<?> type) {
        Set<String> members = new TreeSet<>();
        for (Method method : type.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers()) && !method.isSynthetic() && !method.isBridge()) {
                StringJoiner parameters = new StringJoiner(",", method.getName() + "(", ")");
                for (Class<?> parameter : method.getParameterTypes()) {
                    parameters.add(parameter.getSimpleName());
                }
                members.add(parameters.toString());
            }
        }
        for (Constructor<?> constructor : type.getDeclaredConstructors()) {
            if (Modifier.isPublic(constructor.getModifiers())) {
                members.add("new " + constructor);
            }
        }
        for (Field field : type.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers())) {
                members.add("field " + field.getName());
            }
        }
        return members;
    }
}
