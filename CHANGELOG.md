# Changelog

What each version of `ltr8-jsonpointer` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## 1.1.0 - YYYY-MM-DD

A format reads and writes a pointer in place of 1.0.0's parsers (ltr8-io/ltr8-io-standards#99). Against 1.0.0 it
removes released names, so a caller of 1.0.0 changes its calls, as below.

What a caller of 1.0.0 loses:

- `JsonPointerParser` and `JsonPointerParser.Builder`, with the builder's `reading`, `maxLength(int)`, `minLength(int)`
  and `build`, and the parser's `parse`, `tryParse` and `isValid`, of a text, a range and octets, and `parse` from a
  start.
- `JsonPointerRefusal`, with `of`, `throwing`, `SyntaxFunction` and `LengthFunction`: a refusal that answered a value
  in place of the pointer.
- `JsonPointer.parser()` and `fragmentParser()`; `JsonPointer`'s static `parse`, `tryParse`, `isValid`,
  `parseFragment`, `tryParseFragment` and `isValidFragment`, of a text, a range and octets; and its
  `writeText(StringBuilder)`, `writeText(byte[], int)` and `writeFragment(byte[], int)`.

What it gains:

- `JsonPointerFormat`: one immutable object that reads a pointer and writes it, made by `JsonPointerFormat.builder()`
  with `form`, `minLength(long)`, `maxLength(long)`, `readRefusal` and `writeRefusal`. `JsonPointerFormat.STANDARD`
  and `JsonPointerFormat.FRAGMENT` are the two forms, `JsonPointerFormat.Form`, of no other option, and `form()`,
  `minLength()` and `maxLength()` answer what holds, the default included. Its reads are `readJsonPointer`,
  `readString` and `readValue`, the value function given at the read, from its start or from one given, with a
  `tryRead` beside each and `isValid`, each of a `CharSequence`, a range of one and a range of a `byte[]`. Its writes
  are of a `JsonPointer`, a caller's tokens and a `String` into a `StringBuilder`, and of a `JsonPointer` into a
  `byte[]`, with `isWritable` of a text, a pointer and tokens, true exactly where the write would write.
- `JsonPointerFormat.ReadRefusal` and `JsonPointerFormat.WriteRefusal`, whose methods answer the exception a refused
  read or write throws, and never a value; `throwing()` of each is the default, and no method has a default. Each is
  handed the format that refused, then why. A read's `syntax` and `length` are handed the very sequence the read was
  given, and its range; `length` the constraint, the count of code points, counted only for the refusal, and the
  bound. A write's `syntax`, of a `String` alone, is handed the caller's text; its `length`, of every write, no value
  and no text; and its `unwritable`, of a caller's tokens alone, the reason and nothing of the value.
- `JsonPointerTextException`, an `IllegalArgumentException` and no `JsonPointerParserException`, with a `reason()` of
  its own enum, `JsonPointerTextException.Reason`, whose one member is `LONE_SURROGATE`: what a write of a caller's
  tokens throws by default where a token holds a surrogate that is not half of a pair, which no form spells.
- `JsonPointerFormat.maxLengthCeiling()`, a `long`: the greatest `maxLength` the builder takes for the format's form,
  8,192 in the text form and 65,536 in the fragment form, from the same source as the builder's check. A
  `MAX_LENGTH` refusal whose `bound()` is the format's `maxLengthCeiling()` cannot be moved by raising the option
  (ltr8-io/ltr8-io-standards#118).
- `JsonPointerConstraintException.count()`, a `long`: the code points of the text its `MIN_LENGTH` or `MAX_LENGTH`
  was held to, of the text read, or of the text a write would have written in the format's form. Every constraint is
  a length, so every refusal has one. It is the `count` a read's and a write's `length` refusal are handed, and the
  hub's suite at version 3 states it beside each refusal for a length. The exception allocates 8 bytes more for it: a
  read refused for its length allocates 2,904 bytes where it throws, in the interpreter.
- The conformance suite is at version 3 of the case format. The tests read the hub at
  `2c12baeca144dd31e583e82f239435b4dcd0ef36`, 4,031 cases in 19 files, and pass every one, skipping none: a value is
  written under the options the case sets, through every write and check of the format, and a refusal's reason or
  constraint and the count and the bound of a length are compared, of a read and of a write.

What it must change:

- Each removed call becomes a call on a format, and the table below gives the one for each. A refusal of the
  caller's answers an exception and not a value; a value in place of a refusal is a `tryRead`'s empty.
- `JsonPointerConstraintException.bound()` is a `long`, and was an `int`. The builder's figures are a `long`, and
  `build()` refuses one past an `int`.
- A write is held to the format's `maxLength` and `minLength`, as a read is, so `STANDARD` refuses to write a pointer
  of more than 1,024 code points, which `writeText` wrote. `text()` and `fragment()` are not held.
- A fold whose last value is null throws a `NullPointerException` from `readValue` and `tryReadValue`, where 1.0.0's
  `parse` answered null and `tryParse` empty; a read of the empty text from a null start throws the same, where
  `parse` answered the start.

`JsonPointer`'s other members, `JsonPointerValue`, `JsonPointerParserException`, `JsonPointerSyntaxException` and its
`Reason`, and `JsonPointerConstraintException`'s `Constraint` are unchanged. The README and the Javadoc of
`JsonPointer.parseFragment` said `%7E30` is the escape `~0`. It is not: it decodes to `~30`, whose `~3` is no escape,
and is refused. `%7E0`, `~%30` and `%7E%30` are each the escape `~0`.

### What each removed method is now

| Removed | The call that replaces it |
|---|---|
| `JsonPointer.parse(text)`, and of a range and of octets | `JsonPointerFormat.STANDARD.readJsonPointer(text)`, and the same |
| `JsonPointer.tryParse(text)`, and the same | `JsonPointerFormat.STANDARD.tryReadJsonPointer(text)` |
| `JsonPointer.isValid(text)`, and the same | `JsonPointerFormat.STANDARD.isValid(text)` |
| `JsonPointer.parseFragment(text)`, `tryParseFragment`, `isValidFragment`, and the same | `JsonPointerFormat.FRAGMENT.readJsonPointer(text)`, `tryReadJsonPointer`, `isValid` |
| `JsonPointer.parser()` | `JsonPointerFormat.builder()` |
| `JsonPointer.fragmentParser()` | `JsonPointerFormat.builder().form(Form.FRAGMENT)` |
| `JsonPointerParser<JsonPointer>`, `JsonPointerParser.Builder` | `JsonPointerFormat`, `JsonPointerFormat.Builder` |
| `JsonPointerParser.parse(text)`, `tryParse`, `isValid` | `format.readJsonPointer(text)`, `tryReadJsonPointer`, `isValid` |
| `Builder.reading(value, refusal)` and `parser.parse(text)` | `builder.readRefusal(refusal)`, and `format.readValue(text, value)` |
| `parser.parse(text, start)`, and of a range and of octets | `format.readValue(text, start, value)`, and the same |
| `parser.tryParse(text)` of a value function | `format.tryReadValue(text, value)` |
| `JsonPointerRefusal<T>`, `JsonPointerRefusal.of(syntax, length)` | `JsonPointerFormat.ReadRefusal`, whose methods answer the exception to throw; a value in place of a refusal is `tryReadValue`'s empty |
| `JsonPointerRefusal.throwing()` | `JsonPointerFormat.ReadRefusal.throwing()`, the default |
| `pointer.writeText(builder)` | `JsonPointerFormat.STANDARD.write(builder, pointer)`, which holds the format's `maxLength` |
| `pointer.writeText(bytes, offset)` | `JsonPointerFormat.STANDARD.write(bytes, offset, pointer)` |
| `pointer.writeFragment(bytes, offset)` | `JsonPointerFormat.FRAGMENT.write(bytes, offset, pointer)` |
| `Builder.maxLength(int)` and `minLength(int)` | `Builder.maxLength(long)` and `minLength(long)` |
| `JsonPointerConstraintException.bound()`, an `int` | `bound()`, a `long` |

## 1.0.0 - 2026-12-17

The first release. It reads and writes the JSON Pointers of RFC 6901, as a pointer's text and as a URI fragment
identifier without its `#`, strictly (ltr8-io/ltr8-jsonpointer#6). It needs Java 21, and its module is
`io.ltr8.jsonpointer`.

- `JsonPointer`, immutable and equal by its tokens: `parse`, `tryParse` and `isValid`, and the same three of a
  fragment, each of a `CharSequence`, a range of one, or a range of a `byte[]` of UTF-8; `of`, `tokens`, `size`,
  `token`, `parent` and `child`; `text` and `fragment`; `writeText` into a `StringBuilder` or a `byte[]` and
  `writeFragment` into a `byte[]`, with `textOctets()` and `fragmentOctets()`, which, as `fragment()` does, throw
  `ArithmeticException` past an `int` (ltr8-io/ltr8-jsonpointer#8). An index counts UTF-16 units of text and octets of
  an array.
- `JsonPointer.parser()` and `fragmentParser()`, a `JsonPointerParser.Builder` with `maxLength` and `minLength`. Every
  read holds its text to a length in code points: 1,024 for a pointer and 8,192 for a fragment by default, and 8,192
  and 65,536 at most. Each maximal subpart of octets that are no UTF-8 counts one (ltr8-io/ltr8-jsonpointer#12,
  ltr8-io/ltr8-jsonpointer#28).
- A parser's builder binds what a parse makes: `reading(value, refusal)` takes a `JsonPointerValue`, a fold over the
  tokens, and a `JsonPointerRefusal`, whose `syntax` and `length` are both required, and gives a
  `JsonPointerParser<T>`. `parse(text, start)` folds from a start value given, such as the document a pointer is
  evaluated in. `JsonPointerValue.of`, `JsonPointerValue.pointer()`, `JsonPointerRefusal.of` and
  `JsonPointerRefusal.throwing()` make the usual ones (ltr8-io/ltr8-jsonpointer#37).
- `JsonPointerParserException`, sealed over `JsonPointerSyntaxException`, with a `reason()` and an `index()`, and
  `JsonPointerConstraintException`, with a `constraint()` and its `bound()`, the figure the length was held to. A
  caller switches over the two with no `default`, or catches `IllegalArgumentException`; a new kind is a change a caller
  sees (ltr8-io/ltr8-jsonpointer#42). A refusal holds nothing of the text, and is safe to log
  (ltr8-io/ltr8-jsonpointer#31). Refusals are not meant to be serialized; no serialized form is kept between versions.
- `isArrayIndex`, `arrayIndex`, to 2^53 - 1, and `isAfterLast`, the questions RFC 6901 section 4 asks of a token.
- One dependency, ltr8-unicode-units 1.0.0, which counts the length and judges UTF-8.
