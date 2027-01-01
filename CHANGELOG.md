# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Changed
- A Kuwait number without 965 gets a clear message: add 965 in front.

## [0.8.0] - 2027-01-01

### Changed
- One API call takes up to 500 numbers, before 200. A longer list is split into groups of 500.
- The list of error codes matches the API documentation: ERR005 and ERR034 are gone.

### Fixed
- Bug fixes.
## [0.7.0] - 2026-12-30

### Added
- `UNKNOWN_OUTCOME` result code: a send that got no clear answer is now reported as unknown, so that you can check your account before you send it again. A send is never repeated automatically after it.
- A `send()` to more than 200 numbers lists the failed batches, and an answer that cannot be read says so with its HTTP status.
- Optional client reference on `send()`, so that a repeated call does not send the same SMS twice. It works with up to 200 numbers per call; more is refused.
- `REFERENCE_REUSED` result code: a reference used again for a different message is refused and nothing is sent.

### Changed
- Message cleaning keeps text such as "1 < 2", and phone numbers with digits other than 0-9, Arabic or Persian are refused.

### Fixed
- Bug fixes.

## [0.6.1] - 2026-12-24

### Changed
- The client writes a log file only when you give it a path. If you want a log, use a full path outside any web folder. A path that you already set in `KWTSMS_LOG_FILE` stays in use. Delete any `kwtsms.log` that an older version left in your project folder.

## [0.6.0] - 2026-12-20

### Added
- Error codes ERR034, ERR035, ERR036, ERR037 (HTTPS required).
- KWTSMS_TEST_MODE also accepts true, yes and on (any case).

### Changed
- Breaking: credit values keep decimals: `SendResult.getPointsCharged()` returns `Double` (was `Integer`), `BulkSendResult.getPointsCharged()` returns `double` (was `int`).
- Credit values use the exact decimal values when the API sends them.

### Fixed
- Bug fixes.

## [0.5.0] - 2026-11-06

### Added
- Client identifies itself with name and version; optional app name argument.

### Changed
- Package author and license holder are now kwtSMS.

## [0.4.0] - 2026-03-13

### Added
- Country-specific phone validation.
- Trunk prefix handling in phone normalization.
- Zero Dependencies badge in README.

### Removed
- Built-in CLI. Replaced by the standalone [kwtsms-cli](https://github.com/kwtsms/kwtsms-cli).

## [0.3.0] - 2026-03-06

### Added
- Raw API example and examples 01-06.
- Auto-release and auto-merge workflows.
- `status()` and `deliveryReport()`.

## [0.2.0] - 2026-03-06

### Changed
- Credential placeholders prefixed with `java_` in docs and examples.

## [0.1.0] - 2026-03-06

### Added
- Initial release
- `KwtSMS` client with `verify()`, `balance()`, `send()`, `sendBulk()`, `validate()`, `senderIds()`, `coverage()`, `status()` and `deliveryReport()`
- Phone and message utilities
- Error code map with developer-friendly messages
- `.env` loader
- JSONL logging
- Zero runtime dependencies (Java 8+ stdlib only)
- Unit and integration tests
