# Changelog

All notable changes to this project are documented in this file. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/).

## [0.1.0] - 2026-12-27

### Added

- `Fuse`, a port of Fuse.js 7.5.0: fuzzy search over strings, maps, records, beans and objects; weighted and
  nested keys with their own getters; threshold, location, distance and ignoreLocation; includeScore and
  includeMatches; minMatchCharLength and findAllMatches; case and diacritics options; field-length norms;
  custom sorting and limits; `add`, `remove` and `removeAt`.
- Extended search operators, logical queries (`$and`, `$or`, `$path`/`$val`, built with `FuseQuery`) and token
  search with IDF weights.
- `FuseIndex.create` / `Fuse.createIndex` and `FuseIndex.parse` / `Fuse.parseIndex`, with the same JSON as
  Fuse.createIndex and Fuse.parseIndex.
- `Fuse.match` and `FuseOptions.fromMap` for Fuse.js options objects.
- Tests that run random scenarios in Fuse.js with Node.js and compare results, scores, match ranges and index
  JSON byte for byte.

[0.1.0]: https://github.com/Abdulmoueed6Alvi/fuse-java/releases/tag/v0.1.0
