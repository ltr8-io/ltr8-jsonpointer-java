# ltr8-jsonpointer — RFC 6901 JSON Pointer

A Java library, `io.ltr8.jsonpointer`, for the JSON Pointer of RFC 6901. Its runtime dependencies are of the ltr8 family
alone: it may depend on another ltr8 library, and on nothing outside the family. It has one, ltr8-unicode-units
(`io.ltr8:ltr8-unicode-units`, module `io.ltr8.unicode.units`), at 1.0.0: a text's length in UTF-8 and the
judgement of its code points, a lone surrogate or octets that are no UTF-8, are that library's, and this one holds no
copy of them. Where the JDK answers one of those questions alike and faster,
ltr8-unicode-units takes the JDK's answer itself; this library does not go round it.

The library reads a pointer's text (§3) and its URI fragment identifier (§6) to its reference tokens and writes them
back, and answers §4's rule for a token that indexes an array. It evaluates nothing against a document. What it
answers is settled at the hub.

`README.md` is the account a consumer reads. Outstanding work is the hub's issues, and this repository keeps no list
of its own.

This repository is the Java port of the ltr8-jsonpointer project, one library in several languages, managed from its hub,
`../ltr8-jsonpointer` (`ltr8-io/ltr8-jsonpointer`). The hub holds what every port shares: the issues, the conformance suite
(`conformance/`), each question's name in each language (`docs/surface.md`), the differences that are deliberate
(`docs/differences.md`) and the rules of a release (`docs/releasing.md`).

- **No port is the reference.** Two ports that differ are settled by RFC 6901, and never by what another port
  answers.
- **The value's type is the host's, where it has one.** A JSON Pointer is answered with the JDK's own type for it, where the
  JDK has one, preferably an immutable one, and no new type is defined beside it: the library parses strictly itself, answers
  with the JDK's type, and adds what the type lacks as functions over it. Where the JDK has no such type, or its type cannot
  hold the standard's value exactly, the library defines its own. The ports agree in their answers, not in their types.
- **A parser refuses with a typed syntax exception** that carries a stable reason code and an index, and nothing
  returns null. The reason and the index are the contract between ports; the message is this port's own. A check that
  answers a boolean, with no exception, may stand beside a parser.
- **A change starts from an issue at the hub**, which commits and pull requests reference as
  `Refs ltr8-io/ltr8-jsonpointer#N` and never close: an issue that names ports is closed at the hub, when its fix is
  released in every port it names. No issue is opened in this repository, and no pull request is taken from outside
  the project: a change is made across every port at once.
- **The ports agree on `MAJOR.MINOR`, and the patch is this port's own** (ltr8-io/ltr8-io-standards#70). Every port at
  `X.Y` gives the answers of the conformance suite at `X.Y`, which is the hub at the tag `vX.Y.0`, but for the
  differences `docs/differences.md` lists. A minor or major version changes what a caller sees, and is released in
  every port together. A patch fixes this port alone: a defect against the suite, the cost, the build, or packaging
  that Java alone needs and that breaks no dependent. It changes no answer the suite asks for, and moves no other
  port's number. A prerelease, `-SNAPSHOT`, is this port's own and claims no alignment.

The library was prepared in the TSON implementation for Java, `litterat/ltr8-io-tson-java`, and imported from it. A
commit imported from there carries an `Imported-from:` trailer naming the original, and an issue or pull request such a
message names is that repository's (`litterat/ltr8-io-tson-java#N`).

**The value is the library's own `JsonPointer`.** The JDK has no type for a JSON Pointer: `java.net.URI` hands back a
fragment as text, and nothing in the JDK reads it to tokens. `JsonPointer` is immutable and equal by its tokens, and
holds §4's functions over a token as its static members. `JsonPointerFormat` reads it and writes it, in the text form or
the fragment form, a named option, and is made by `JsonPointerFormat.builder()`: `STANDARD` and `FRAGMENT` are the two
of no other option. Its builder takes a `JsonPointerFormat.ReadRefusal` and a `JsonPointerFormat.WriteRefusal`, nested
in the format, which answer the exception a refusal throws and never a value; a read takes the caller's
`JsonPointerValue`, which folds the tokens, at the read itself. This shape is an experiment
(ltr8-io/ltr8-io-standards#99), on the branch `experiment/format`, and not settled at the hub.

## Build

```
scripts/fetch-suite.sh           # the conformance suite at the hub commit SUITE_PIN names, into .suite/
./gradlew build                  # compiles, generates the Javadoc (doclint) and runs the tests
./gradlew test --tests "io.ltr8.jsonpointer.<a test class>"
./gradlew parseAllocation        # what each read and write allocates, in the interpreter; `build` runs it
./gradlew publishToMavenLocal    # unsigned, and needs no key
scripts/check-line-length.sh     # lines this working tree adds over 125 characters
```

The build compiles for Java 21 on whichever JDK runs it. The tests run on that JDK, so a change is tested on Java 21
and on the latest by running the build under each (`JAVA_HOME`).

JDKs on the development machine are installed with SDKMAN, one directory a version under
`~/.sdkman/candidates/java/` (list it for what is there): `JAVA_HOME=~/.sdkman/candidates/java/<version> ./gradlew build`.

The module is `io.ltr8.jsonpointer`, and exports the one package of that name and requires `io.ltr8.unicode.units`,
not transitively.

The tests include the project's conformance suite, which `HubVectorsTest` reads from `.suite/cases/` through
`HubSuite`: the hub's `conformance/cases/` at the commit `SUITE_PIN` names, whose `README.md` is the contract the
reader is written to. `scripts/fetch-suite.sh` fetches it, from the sibling `../ltr8-jsonpointer` when that holds the
commit and otherwise from GitHub, replaces a `.suite/` at another commit and leaves one at the pin alone. CI runs it
before the build. Without `.suite/`, or with `.suite/PIN` other than `SUITE_PIN`, the reader fails and says to run the
script; it never skips. `.suite/` is ignored by git and is in no jar. The reader is the test package `io.ltr8.vectors`,
which reads version 3 of the case format every ltr8 hub's suite shares, and refuses any other, with `HubVectorsTest`
and `HubWrites`, which ask every read and write of the library. A run reports its totals in the test's output
(`build/test-results/test/TEST-io.ltr8.jsonpointer.HubVectorsTest.xml`): every case run and passed, none skipped.
Moving the pin is a change of its own, and the report gives the count of cases run, which `HubVectorsTest` asserts
with its other figures at the pin: the cases whose count is compared, and the spellings out of bounds.

## A change

All work goes through a pull request: a branch off `main`, a pull request against `main`, and nothing committed to
`main` directly. A commit to a branch waits for nothing.

A pull request of code is assessed by an agent that did not write it, one given this repository and the pull request
and nothing else, and its assessment is a comment on the pull request. Code is everything but prose: sources, tests,
the build, the workflow and the scripts. A pull request of documentation alone, the Markdown files, needs no
assessment. The hub's manager merges, as a merge commit, when the assessment is clean and CI is green for the head
commit. A finding goes back to the writer, and the pull request is assessed again.

Whoever writes a change does not assess it and does not merge it.

### Before a pull request

Run these and report the results; fix what fails.

1. **Tests for the area, then `./gradlew build`, on Java 21 and on the latest Java installed.** The build compiles for
   21 whichever JDK runs it, and the tests run on that JDK: `JAVA_HOME=<jdk> ./gradlew build` for each. `build` runs
   javadoc, so a dangling `{@link}` fails here. Count the tests that ran from `build/test-results`, not the last line.
2. **A fix's test fails without the fix.** Undo the main-code change in the working tree, rerun the new test, watch it
   fail, restore. Say in the report that you did. A test that passes either way guards nothing.
3. **`scripts/check-line-length.sh main`**: lines the branch adds over 125 *characters*. Long lines already in a
   touched file are not this change's to fix.
4. **Comments in every edited class say why, never what**: the ones the edit made untrue or unnecessary are deleted,
   and none was added to describe the change (Conventions).
5. **`README.md` says what the library now does.** A change a caller can see changes the README in the same pull
   request.
6. **This file's invariants are updated only if an invariant changed**, and each still names the test that holds it.
7. **Check the hub's open issues**, which are the outstanding work (`gh issue list -R ltr8-io/ltr8-jsonpointer`). Ask of
   *each* "does this branch settle it, or make it false?", not only the issue the work started from, and name each one that
   it does in the report, for the manager. Closing an issue is the hub's.

### The pull request

1. The issue at the hub that the work starts from (`gh issue view <n> -R ltr8-io/ltr8-jsonpointer`): the defect or the goal,
   with the reproduction, and the durable record of *why*. It exists before the work does. No issue is opened in this
   repository; where the work has none at the hub, say so and wait for it.
2. One commit, or the cadence the manager set; the message ends `Refs ltr8-io/ltr8-jsonpointer#N`, then the co-author line.
   Never a closing keyword (`Closes`, `Fixes`), in the commit or in the pull request: it would close the hub issue at the
   merge, and an issue that names ports closes when its fix is released in every port it names.
3. `git push -u origin <branch>`, then `gh pr create --base main`.
4. CI, matched to the head commit: `gh pr checks --watch` can return at once with the *previous* commit's finished
   run.

   ```
   SHA=$(git rev-parse HEAD)
   gh run list --commit "$SHA" --json databaseId,status,conclusion
   gh run watch <id> --exit-status        # never piped: a pipe reports the last command's status
   ```

   Report the pull request's link and the conclusion for that SHA. Then stop: the assessment and the merge are not
   the writer's.

## Releasing

A release waits for the owner's word for that version, and it is the one thing here that does. It goes to Maven
Central as one signed archive, and once published it is permanent. A minor or major version is the project's: every
port releases it together, each by its own steps, under the rules of the hub's `docs/releasing.md`, and a port with
nothing to change still releases the number. A patch is this port's own: it is released here alone, by the same steps,
and moves no other port's number. Only Gradle's own plugins take part; the upload is `curl`.

1. A pull request sets `version` in `build.gradle.kts` to the release, gives the changelog's `## Unreleased` its version
   and day, and gives the README its coordinates in place of "Nothing is released yet." It is merged, and CI is green for
   its merge commit on `main`, matched by SHA. On the owner's word that commit is tagged `v<version>`.
2. `./gradlew centralBundle`, on that tag, makes `build/central/ltr8-jsonpointer-<version>-central-bundle.zip`: the jars,
   the POM and the module metadata, each with its signature and checksums. It refuses a snapshot. The signer is the
   `gpg` on the path, with its default key or the one `signing.gnupg.keyName` names in `~/.gradle/gradle.properties`.
   A machine with no keyring passes the private key, ascii-armoured, in `ORG_GRADLE_PROJECT_signingKey` and its
   passphrase in `ORG_GRADLE_PROJECT_signingPassword`.
3. `scripts/upload-central-bundle.sh <the zip>` uploads it, with a Central Portal user token in
   `CENTRAL_TOKEN_USERNAME` and `CENTRAL_TOKEN_PASSWORD`. Maven Central validates the bundle and holds it.
4. The owner publishes the held deployment in the Central Portal. Nothing else publishes it.
5. A pull request sets `version` to the next snapshot.

## Conventions

- Java 21, and no runtime dependency outside the ltr8 family; JUnit (Jupiter) for tests only.
- **A comment says why, never what.** The code says what it does and a test's name says what must hold. A comment
  earns its place with the invariant a reader would break or the reason the obvious alternative is wrong. Present
  tense, current contract: no dates, no "used to", no "no longer". An edit deletes the comments it makes untrue.
- Public API (the exported package) is the one place a comment says what: what a caller may pass and what comes back.
  Javadoc and the README describe RFC 6901 in words that read without the RFC.
- A behaviour is pinned by a test that asserts results exactly, and a fix's test is shown to fail without the fix.
- Lines are at most 125 characters, comments and code.
- No literal control, BOM, NEL, LS or PS character and no lone surrogate in source or tests: `\uXXXX` escapes.
- Every jar carries `LICENSE` and `NOTICE` in its `META-INF`. `LICENSE` is the one every ltr8 repository carries.

## Invariants

Each is easy to break silently; the test that holds it is named.

- **The whole text is judged before any token is walked.** `PointerScanner` makes two passes, so a refused text is
  never handed to a caller's `JsonPointerValue`, whose `start()` is not called for it either, and a pointer's array is
  sized once (`CallerFunctionsTest.aRefusedTextIsNeverHandedAToken`).
- **A format holds no value it folds, and no value function.** The start is the read's argument, or the value
  function's `start()`, called once a read given none; a start bound to the format would be shared by every read and
  every thread (`CallerFunctionsTest.aReadGivenNoStartBeginsFromAFreshValueOfTheValueFunction`,
  `aReadGivenAStartBeginsFromIt`, `PublicSurfaceTest.theValueFunctionIsGivenAtTheReadAndTheRefusalsToTheBuilder`).
- **`JsonPointerValue.pointer()` is recognised by identity** and the pointer built directly, its array sized once;
  folded through `child` it would copy the array at each token. The two agree, from every start, null included: a
  read of the empty pointer answers its start, whatever the value function, and throws where that is null
  (`FormatTest.thePointerValueAgreesWithAFoldThroughItsOwnMethods`,
  `CallerFunctionsTest.thePointerValueReadsThePointerAfterItsStartsTokens`, `FormatParseAllocationTest`).
- **A `tryRead` and `isValid` never call the refusal, nor make an exception**, and `isValid` calls no value function
  (`FormatTest.neitherATryReadNorTheCheckCallsTheRefusal`).
- **No read answers null.** A value function may not answer null: every read through it, `readValue` and
  `tryReadValue` alike, throws a `NullPointerException` whose message is `the value function answered null`, so an
  empty `tryReadValue` always means a refusal. What a fold answers is its last value
  (`FormatTest.theValueFunctionIsGivenAtTheReadAndCalledOnlyForATextAdmitted`,
  `CallerFunctionsTest.aFoldWhoseLastValueIsNullThrowsFromAReadAndATryRead`).
- **Every refusal method is handed the format that refused**, after what was read or written and before why, and
  every figure is a `long`; an accessor of an option answers what holds in the format, the default included, and a
  `length` is handed its bound, though the format answers it too
  (`FormatTest.eachRefusalIsToldWhyAndWhereAndItsAnswerIsThrown`, `HubWrites.Answering`, the caller's refusal of every
  write the suite asks, `FormatTest.theBuilderHasTheFormsBoundsAndRefusesWhatNoFormatHas`).
- **Every index is into the text as given**, not from a range's start
  (`FormatTest.everyIndexIsIntoTheTextAsGivenAndNotFromTheRange`).
- **`isWritable` is true exactly where the write writes**, and a pointer read is one written, but for a fragment read
  under a `minLength` in more code points than its fewest encodings
  (`FormatTest.aPointerReadIsWrittenSaveAFragmentWrittenShorterThanItsMinLength`, `HubVectorsTest`'s check of every
  write, and its spellings out of bounds, `choice-length-limit.fragment.as-written.6` and `.7`).
- **A refusal answers the exception to throw, and the format throws it**; one that answers null is a
  `NullPointerException`, never a value (`FormatTest.eachRefusalIsToldWhyAndWhereAndItsAnswerIsThrown`,
  `FormatTest.aRefusalThatAnswersNullIsThrownAsANullPointerException`).
- **A write appends what the same format reads back as the same pointer, and refuses where that read would**, the
  text's length judged as a read judges it and nothing appended or written when refused
  (`FormatTest.aWriteIsReadBackOrRefusedAsTheReadRefusesItsText`, and `HubVectorsTest`'s `value` cases and writes of
  each value read, by the format of the case's options, through every write and check, `HubWrites`).
- **A refusal for a length carries its count**: `JsonPointerConstraintException.count()`, the code points of the text
  read, or of the text the write would have written in the format's form, the count the refusal functions are handed;
  every constraint is a length, so every refusal has one (`LengthBoundTest.aLengthRefusalCarriesTheCountOfItsText`,
  and `HubVectorsTest`, which compares the count and the bound of every refusal for a length, read or written).
- **A text's length is judged before anything else of it**, and is its code points, a lone surrogate one; of octets,
  the code points they decode to, each maximal subpart of an ill-formed sequence one. Every bound is the library's
  own, so none is counted in octets. ltr8-unicode-units' `CodePoints.isShorterThan` and `CodePoints.isLongerThan`
  answer it as two questions, neither made from the other, and each reads no more of the text than tells: none of a
  text of up to its bound in units (`LengthBoundTest.everyTextIsHeldToItsCodePoints`,
  `LengthBoundTest.aTextOfUpToItsBoundInUnitsIsReadByTheScanAlone`, `LengthBoundTest.aTextIsCountedNoFurtherThanTells`,
  `HubVectorsTest`'s `choice-length-limit`).
- **No text of more than twice its bound in UTF-16 units, or four times in octets, is read**, so a refusal's cost
  does not grow with the text (`LengthBoundTest.noCharacterIsReadOfATextOfMoreThanTwiceTheBound`).
- **`STANDARD` and `FRAGMENT` are the formats of the defaults**, and the README's table states the defaults and the
  greatest bounds (`HubVectorsTest`, `LengthBoundTest.theReadmeStatesTheBounds`).
- **A format answers its ceiling**, `maxLengthCeiling()`, the greatest `maxLength` its builder takes, by its form:
  8,192 or 65,536. The builder's check and the accessor share one source, `ceiling(Form)`, so the two cannot part. A
  `MAX_LENGTH` refusal whose `bound()` is the format's `maxLengthCeiling()` cannot be moved by raising the option
  (`LengthBoundTest.aFormatAnswersItsCeilingWhichTheBuilderTakesAndATextPastItIsRefusedWithIt`).
- **The refusal is the first in text order of the lowest layer that refuses**: the fragment's grammar (`CHARACTER`,
  `PERCENT`), then the encoding (`ENCODING`), then the pointer (`START`, `ESCAPE`). `Reason` declares them in that
  order (`TextParseTest.theEncodingIsJudgedBeforeThePointer`, `TextParseTest.theFirstRefusalOfThePointerIsGiven`,
  `PublicSurfaceTest.theReasonsAreTheFiveCodesInLayerOrder`).
- **An index counts the caller's unit from the start of the caller's buffer**: UTF-16 units over a `CharSequence`,
  octets over a `byte[]`, never from the start of the range
  (`TextParseTest.aRangeIsReadInPlaceAndItsIndicesAreIntoTheBuffer`, `TextParseTest.theRefusalOverOctetsCountsOctets`).
- **Escapes are read from left to right**, so `~01` is the token `~1`, as §4 requires; a `~` is written before a `/`
  is (`TextParseTest.escapesAreReadLeftToRightSoTildeZeroOneIsTildeOne`, `ValueTest.theTextEscapesTildeBeforeSlash`).
- **A pointer is a sequence of code points.** A lone surrogate in a `CharSequence` and octets that are not well-formed
  UTF-8 are refused as `ENCODING`, `of` and `child` refuse a token holding a lone surrogate, and a write of tokens
  refuses one through its refusal's `unwritable`, `LONE_SURROGATE` of `JsonPointerTextException.Reason`, so every text
  written is well-formed UTF-8 (`TextParseTest.aLoneSurrogateIsRefusedAtItselfWhereverItIs`,
  `ValueTest.aTokenMustBeAStringOfCodePoints`, `FormatTest.aWriteByTokensTakesWhatAReadHandsAValueFunctionAndNoMore`).
  The scan hands the judgement to ltr8-unicode-units at the first surrogate, or the first octet beyond ASCII, and the
  rest is judged whole from there, so no surrogate or octet after it is a `/` or a `~`. The fragment judges the octets
  its percent-encodings stand for one at a time, as each is decoded, by the Unicode Standard's Table 3-7 in
  `PointerScanner`: ltr8-unicode-units judges octets in an array, and a fragment's are not in one (`HubVectorsTest`'s
  `percent-utf8`, `OracleFuzzTest`).
- **The fragment is RFC 3986's `fragment` without the `#`**, ASCII alone, and a fragment is written with the fewest
  percent-encodings, in upper case (`FragmentParseTest.theHashIsNotPartOfTheFragment`,
  `FragmentParseTest.theFragmentIsWrittenWithTheFewestEncodingsInUpperCase`).
- **An array index's value is at most 2^53 - 1**, the greatest integer every port holds exactly; past it, and for a
  token that is no index, it is -1 (`ArrayIndexTest.theValueIsFromZeroToTwoToTheFiftyThreeLessOne`).
- **A write into a `byte[]` refuses an array too short before writing anything**
  (`ValueTest.aWriterRefusesAnArrayTooShortBeforeWritingAnything`,
  `FormatTest.aByteWriteRefusesADestinationTooShortBeforeWritingAnything`).
- **Octets are counted in a `long`**: a pointer's tokens may share one `String`, so a small pointer's text may be past
  an int. There `textOctets()`, `fragmentOctets()` and `fragment()` throw `ArithmeticException`, and a writer refuses
  before writing anything (`ValueTest.aTextPastAnIntIsNeverMiscountedNorBegun`,
  `ValueTest.aFragmentPastAnIntIsNeverMiscountedNorBegun`).
- **A long text is made in a builder of its own length**, so that a text that fits a `String` is given
  (`ValueTest.aLongTextIsMadeInABuilderOfItsOwnLength`, which holds the size; no test makes such a text).
- **A character of a text is read by `PointerScanner.charAt`**, never by the sequence's own method, which is an interface
  call in a program that passes sequences of several types, and several times as slow for a `String`
  (`CharacterReadTest`, over the sources).
- **A refusal holds nothing of the text** (ltr8-io/ltr8-io-standards#64): no message, field, accessor or cause holds a
  character or octet of it or a value made from it, so that it is safe to log; a message states the reason and the
  index, or the bound. `RefusalHoldsNothingOfTheTextTest`, which runs every refused text down every path: a new path is
  a new row. A write's `length` is handed no value and no text, of every write; its `syntax`, of a `String` alone, the
  caller's own text; and its `unwritable`, of tokens alone, the reason alone. The library's own keeps none of it
  (`RefusalHoldsNothingOfTheTextTest.noWriteRefusalHoldsAPieceOfTheValue`,
  `FormatTest.eachRefusalIsToldWhyAndWhereAndItsAnswerIsThrown`, `HubVectorsTest`'s written cases).
- **A read's refusal is handed the very sequence the read was given**, with the range; of octets, a view made for
  the call (`FormatTest.aReadsRefusalIsHandedTheVerySequenceTheReadWasGiven`). A `length` is handed the count,
  counted only for the refusal (`FormatTest.eachRefusalIsToldWhyAndWhereAndItsAnswerIsThrown`,
  `LengthBoundTest.noCharacterIsReadOfATextOfMoreThanTwiceTheBound`, which reads through a `tryRead` and `isValid`).
- **No method of `ReadRefusal` or `WriteRefusal` has a default**: a caller answers every kind, and a length refusal is
  never left to a default the caller did not see
  (`FormatSurfaceTest.theRefusalsAnswerAnExceptionForEachKindAndHaveNoDefault`,
  `CallerFunctionsTest.aHeldRefusalAnswersALongTextAndNothingIsFolded`). Nor has `JsonPointerValue`: a `start()` that
  answered null by default would compile a fold as a lambda that then answers null for the empty pointer.
  `JsonPointerValue.of` takes a lambda of each (`PublicSurfaceTest`).
- **The public surface is the one the hub's `docs/surface.md` names**, but for this experiment's format, which the hub
  does not yet name, and nothing else is public, the module
  requiring `java.base` and `io.ltr8.unicode.units` alone, neither transitively (`PublicSurfaceTest`). A member added
  or renamed is a change at the hub first.
- **A read or a write allocates at most what the README states**, measured in the interpreter, each figure a ceiling,
  zero held to zero (`FormatParseAllocationTest`, run by `parseAllocation`): a figure guards against a regression, and
  a JDK that allocates less has made none. The value it is measured against makes each token as the read does,
  through the JDK's own decoder where the read uses it, whose allocation differs between JDK versions, so that it
  cancels. The figures are of one object layout, which `parseAllocation` sets, since JDK 27's
  default differs (24 takes the flag only with experimental options unlocked), and a thrown refusal's of a stack made
  up to a fixed depth, since the runner's is not. A refusal's message is built by concatenation, never
  `String.format`, whose `Formatter` allocates differently on each JDK.
- **Every case of the hub's suite, at the commit `SUITE_PIN` names, holds through every entry point**, none skipped,
  and the port declares it lacks no capability, as the hub's `docs/differences.md` says (`HubVectorsTest`). A pointer's
  own text, `text()`, `toString()` and `fragment()`, is no write the suite asks: it is held to no length, and is asked
  of a value read alone. A token with a lone surrogate, which `JsonPointer.of` refuses, is asked of the write by tokens.
- **The reader proves its own comparisons.** Each case is held to every entry point and question the port has for it
  and to its count compared, and the suite to the cases judged, the counts compared and the spellings out of bounds
  met, at their figures at the pin, and the README's writer's reasons and writer's options to the reader's own
  (`HubWrites.judged`, `HubVectorsTest.tests`, `HubVectorsTest.writers`). The reader asks the format only through
  `Entries`, one method for each of the format's reads, writes and checks, which counts each as it is called and calls
  the format through the handle its counted name looks up, with the class of the text where one form takes several:
  each case is held to how often its shape asks each, and the suite to each one's count at the pin, so a call swapped
  for a sibling is a fault (`HubVectorsTest.entries`, `HubVectorsTest.ASKED`). Each ranged entry point is planted
  reading from 0 and to the end of its text, under each class of text it is asked of, and a recording buffer read one
  past its range; each handle is held to the name it is looked up under. A write's pass is held to its refusal, the
  write by tokens and its check to the list they are handed, and a ranged read of a recording buffer to its range. A
  tally cannot see a comparison turned off, so `HubRunnerTest` plants a wrong answer of each kind the reader compares,
  each entry point answering wrongly alone (`everyEntryPointAnsweringWronglyAloneFails`), and each builder of an
  expected answer; `HubSuiteCapabilitiesTest` and `HubSuiteCaseFaultsTest` plant faults of the suite; and
  `HubSuiteEntryTest` and `HubVectorsEntryTest` run the entry points over a planted suite, and a README of another
  version. Moving the pin moves `HubVectorsTest.ASKED`.
