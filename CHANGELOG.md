# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.1.0] - 2026-12-31

### Added

- add versioned backup restore and SAF file save
- add share-to-watch, shortcuts, and CI job breakdown
- add load more paging for Discover and Stars

### Fixed

- insert changelog sections under Unreleased
- compile against Android 37.1 for Compose 1.13
- harden token restore and drop unused build wiring

### Internal

- add release.ps1 and changelog-driven releases
- stabilize Room schema smoke test and document seams
- add API seams, Room schema export, and first suites
- bump the gradle-minor-patch group across 1 directory with 29 updates
- note that v1.0.1 is published
- bump com.squareup.retrofit2:retrofit from 2.12.0 to 3.0.0
- bump com.squareup.okhttp3:logging-interceptor
- point current work at ROADMAP after v1.0.1 leftovers
- bump com.squareup.retrofit2:converter-moshi
- bump com.squareup.okhttp3:okhttp from 4.10.0 to 5.5.1
