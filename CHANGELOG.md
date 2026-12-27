# Changelog

What each version of `ltr8-jsonpointer` changed. Its `MAJOR.MINOR` is the project's, the same in every
port; its patch is this port's own.

## Unreleased

An experiment for ltr8-io/ltr8-io-standards#99, not for release. It removes released names, which in every port would
be a major version.

- `JsonPointerFormat`: one immutable object that reads a pointer and writes it, made by `JsonPointerFormat.builder()`
  with `form`, `minLength`, `maxLength`, `readRefusal` and `writeRefusal`. `JsonPointerFormat.STANDARD` and
  `JsonPointerFormat.FRAGMENT` are the two forms of no other option. Its reads are `readJsonPointer`, `readString` and
  `readValue`, the value function given at the read, with a `tryRead` beside each and `isValid`, each of a
  `CharSequence`, a range of one and a range of a `byte[]`. Its writes are of a `JsonPointer`, a caller's tokens and a
  `String` into a `StringBuilder`, and of a `JsonPointer` into a `byte[]`, each held to the format's options, with
  `isWritable` of a pointer and of tokens to ask first, true exactly where the write would write.
- `JsonPointerFormat.ReadRefusal` and `JsonPointerFormat.WriteRefusal`, nested in the format, whose methods answer the
  exception a refused read or write throws, and never a value. `throwing()` of each is the default. Every method is
  handed the format that refused, then why: the reason and index, the constraint, the count and the bound, each a
  `long`, or the reason a value is unwritable; the count is counted only for the refusal. A read's refusal is handed
  the very sequence the read was given, and its range. A write's are `syntax`, of a `String` alone, handed the
  caller's text; `length`, of every write, handed no value and no text; and `unwritable`, of a caller's tokens alone,
  handed the reason and nothing of the value. The library's exceptions keep none of what they are handed.
- `JsonPointerTextException`, an `IllegalArgumentException` and no `JsonPointerParserException`, with a `reason()` of
  its own enum, `JsonPointerTextException.Reason`, whose one member is `LONE_SURROGATE`. A write of a caller's tokens
  throws it by default where a token holds a surrogate that is not half of a pair, which no form spells; it threw a
  plain `IllegalArgumentException`, before the length was judged, as it still is.
- `isWritable(CharSequence)`, which answers what `isValid` does, as the write of a `String` judges it.
- Every figure is a `long`: the builder's `maxLength(long)` and `minLength(long)`, a format's `maxLength()` and
  `minLength()`, which answer the bound in force, the default included, and `JsonPointerConstraintException.bound()`.
  Each was an `int`. `build()` refuses a figure past an `int`.
- A read answers no null. A fold whose last value is null throws a `NullPointerException` from `readValue` and from
  `tryReadValue`, which answered null and empty for it; a read of the empty text from a null start throws the same.
- Removed: `JsonPointerParser` and its builder, `JsonPointerRefusal`, `JsonPointer.parser()` and `fragmentParser()`,
  `JsonPointer`'s static `parse`, `tryParse`, `isValid` and their fragment forms, and its `writeText` and
  `writeFragment`. The README's table gives the call that replaces each.
- A write is now held to the format's `maxLength` and `minLength`, as a read is. `text()` and `fragment()` are not.
- The README and the Javadoc of `JsonPointer.parseFragment` said `%7E30` is the escape `~0`. It is not: it decodes to
  `~30`, whose `~3` is no escape, and is refused. `%7E0`, `~%30` and `%7E%30` are each the escape `~0`.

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
