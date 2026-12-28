# Fuse.js for Java

[![CI](https://github.com/Abdulmoueed6Alvi/fuse-java/actions/workflows/ci.yml/badge.svg)](https://github.com/Abdulmoueed6Alvi/fuse-java/actions/workflows/ci.yml)
[![JitPack](https://jitpack.io/v/Abdulmoueed6Alvi/fuse-java.svg)](https://jitpack.io/#Abdulmoueed6Alvi/fuse-java)
[![license](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

Fuzzy search for Java: a port of [Fuse.js](https://www.fusejs.io/) 7.5.0, the fuzzy-search library that
JavaScript frontends use for search boxes, command palettes and typo-tolerant filters. Same options, same
results in the same order, same scores and match ranges, same index format. A Spring or Android backend and a
Fuse.js frontend agree on what matches, and an index built in Java loads in the browser.

```java
Fuse<Book> fuse = new Fuse<>(books, FuseOptions.builder()
    .keys(FuseKey.of("title").weight(2), "author.name")
    .includeScore(true)
    .build());

List<FuseResult<Book>> results = fuse.search("old mans wr");
results.get(0).item();    // the Book "Old Man's War"
results.get(0).score();   // 0 is a perfect match, 1 no match
```

## Why

Java has fuzzy string matchers (Levenshtein distance, FuzzyWuzzy ports), but none behaves like Fuse.js, so a
search done on the server gave different results from the same search in the browser. No Java or Kotlin port of
Fuse.js existed until this one.

- **Same results as Fuse.js, to the last bit.** The tests run 20,000 random scenarios (documents, keys, weights,
  every option, plain, extended and logical queries, limits, adds and removes, saved indexes) in Fuse.js on
  Node.js and in Java, and compare every result, score, match range and index byte for byte. Even `Math.pow` is
  V8's own, ported, because Java's gives different last digits.
- **Same index.** `index.toJson()` writes exactly what `JSON.stringify(Fuse.createIndex(keys, docs))` writes, and
  `Fuse.parseIndex(json)` reads what Fuse.js saves.
- **Everything in Fuse.js.** Weighted and nested keys, match ranges for highlighting, extended search operators,
  logical queries, token search, diacritics, `add` and `remove`, `limit`, custom sorting and getters.
- **Your own classes.** Documents can be maps, records, beans with getters, objects with public fields, or plain
  strings.
- **Faster than Fuse.js on Node.** Searching 10,000 documents with three keys takes about 75 ms, against about
  330 ms for Fuse.js on Node.js 22 on the same machine.
- **No dependencies.** Java 11 or newer.

## Install

The package is on JitPack:

```xml
<repositories>
  <repository>
    <id>jitpack.io</id>
    <url>https://jitpack.io</url>
  </repository>
</repositories>

<dependency>
  <groupId>com.github.Abdulmoueed6Alvi</groupId>
  <artifactId>fuse-java</artifactId>
  <version>v0.1.0</version>
</dependency>
```

Gradle: add `maven { url 'https://jitpack.io' }` to your repositories, then
`implementation 'com.github.Abdulmoueed6Alvi:fuse-java:v0.1.0'`.

## Usage

### Lists of strings or of objects

```java
new Fuse<>(List.of("Old Man's War", "The Lock Artist")).search("od man").get(0).refIndex();   // 0

Fuse<Map<String, Object>> fuse = new Fuse<>(books, FuseOptions.builder()
    .keys(
        FuseKey.of("title").weight(2),          // title matches count twice
        "author.name",                          // nested keys, with dots...
        FuseKey.of(List.of("author", "name"))) // ...or as a path, for names that contain dots
    .build());
```

A key reads a map's entry, a record component, a getter (`getName()`, `isActive()`) or a public field, and goes
through lists: with `"chapters.title"` every chapter's title is searched. Numbers and booleans are searched as
text. A key can have its own getter: `FuseKey.of("fullName").getFn(doc -> ((User) doc).fullName())`.

### Options

Every Fuse.js option is here, with the same name and default.

| Option | Default | Meaning |
|---|---|---|
| `keys` | none | Keys to search: strings, paths, `FuseKey`s, or `{name, weight}` maps |
| `threshold` | `0.6` | 0 needs a perfect match, 1 matches anything |
| `location` | `0` | Where in the text the match is expected |
| `distance` | `100` | How far from `location` a match may be |
| `ignoreLocation` | `false` | Search the whole text, whatever its length |
| `includeScore` | `false` | Give each result its score |
| `includeMatches` | `false` | Give each result the matched character ranges |
| `minMatchCharLength` | `1` | Shorter matched ranges are ignored |
| `findAllMatches` | `false` | Keep searching after a perfect match |
| `isCaseSensitive` | `false` | Match upper and lower case exactly |
| `ignoreDiacritics` | `false` | Treat "café" and "cafe" the same |
| `shouldSort` | `true` | Sort results by score |
| `sortFn` | by score | A `Comparator<FuseCandidate>` for the results |
| `useExtendedSearch` | `false` | Turn on the operators below |
| `useTokenSearch` | `false` | Search each query word on its own, weighting rare words |
| `tokenMatch` | `"any"` | With token search, `"all"` needs every query word |
| `tokenize` | words | How token search splits text: a function or a `Pattern` |
| `getFn` | `Fuse::get` | Reads a key's value from a document |
| `ignoreFieldNorm` | `false` | Do not favour matches in shorter fields |
| `fieldNormWeight` | `1` | How much shorter fields are favoured |

```java
fuse.search("scalzi", 5);   // at most 5 results
```

`FuseOptions.fromMap(map)` reads a Fuse.js options object, for instance one shared with the frontend as JSON.

### Match ranges, for highlighting

```java
Fuse<Map<String, Object>> fuse = new Fuse<>(books, FuseOptions.builder().keys("title").includeMatches(true).build());
fuse.search("lock").get(0).matches();
// [{"indices":[[4,7]],"value":"The Lock Artist","key":"title"}]
```

Ranges are inclusive and count UTF-16 code units, as JavaScript does, so they line up with the same text in the
browser.

### Extended search

```java
FuseOptions options = FuseOptions.builder().keys("title").useExtendedSearch(true).build();
fuse.search("'man !lock");     // includes "man" and does not include "lock"
fuse.search("^the | html$");   // starts with "the", or ends with "html"
fuse.search("=\"HTML5\"");     // exactly "HTML5"
```

| Term | Matches |
|---|---|
| `jscript` | fuzzy match |
| `=scheme` | exact match |
| `'python` | includes |
| `!ruby` | does not include |
| `^java` | starts with |
| `!^erlang` | does not start with |
| `.js$` | ends with |
| `!.go$` | does not end with |

A space means AND and `|` means OR. Wrap a term in double quotes to keep spaces in it. As in Fuse.js, all
terms must hold in the same key.

### Logical queries

```java
fuse.search(FuseQuery.and(
    FuseQuery.key("author.name", "scalzi"),
    FuseQuery.or(FuseQuery.key("title", "war"), FuseQuery.key("title", "lock"))));

fuse.search(FuseQuery.path(List.of("author", "name"), "hamilton"));
```

These build the same objects Fuse.js takes (`{$and: [...]}`, `{$or: [...]}`, `{$path, $val}`), so a plain
`Map` parsed from a frontend's JSON works too.

### Token search

```java
Fuse<Article> fuse = new Fuse<>(articles, FuseOptions.builder()
    .keys("title", "body")
    .useTokenSearch(true)
    .tokenMatch("all")
    .build());
fuse.search("distributed lock dynamodb");
```

Each word is matched fuzzily on its own, and words that are rare in the collection count more.

### Indexes: build once, or build in Java and search in the browser

```java
FuseIndex index = Fuse.createIndex(List.of("title", "author.name"), books);
Files.writeString(Path.of("public/search-index.json"), index.toJson());

Fuse<Book> fuse = new Fuse<>(books, options, index);
```

```js
import Fuse from 'fuse.js'

const index = Fuse.parseIndex(await (await fetch('/search-index.json')).json())
const fuse = new Fuse(books, { keys: ['title', 'author.name'] }, index)
```

`Fuse.parseIndex(json)` loads an index saved by Fuse.js.

### Changing the list

```java
fuse.add(new Book("Neuromancer", "William Gibson"));
fuse.remove((book, i) -> book.title().startsWith("The"));   // returns the removed books
fuse.removeAt(0);
```

The list you passed in is copied, so it does not change.

### One text

```java
Fuse.match("wrold", "hello world", FuseOptions.builder().includeMatches(true).build());
// {"isMatch":true,"score":0.46,"indices":[[6,10]]}
```

## Differences from Fuse.js

- Results are `FuseResult` objects with `item()`, `refIndex()`, `score()` and `matches()`; `toMap()` gives the
  Fuse.js shape. `score()` and `matches()` are null unless `includeScore` and `includeMatches` are set.
- A `sortFn` gets `FuseCandidate`s, whose `item()` is the document.
- A custom `tokenize` pattern is a Java regular expression, and every match is a word (like a JavaScript regex
  with the `g` flag).
- `location` is a whole number.
- Fuse.use plugins are not supported.
- Lower-casing, diacritics and the word pattern use Node.js 22's Unicode data (Unicode 17), so they are the same
  on every Java version.

## Development

```sh
cd src/test/js && npm ci && cd ../../..   # Fuse.js 7.5.0, for the comparison tests
mvn test                                  # FUSE_RANDOM_CASES=20000 to run more scenarios
java -cp target/classes examples/SearchBooks.java
```

## License

Apache-2.0, like Fuse.js, which this library ports; see [LICENSE](LICENSE) and [NOTICE](NOTICE).
