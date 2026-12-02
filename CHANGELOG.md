# Changelog

All notable changes to SerieusTracker are listed here.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/), and the project uses [Semantic Versioning](https://semver.org/spec/v2.0.0.html). Until 1.0.0, the app and its file format may still change between minor versions.

## [Unreleased]

### Added

- A search field in My List that filters the list by title as you type. Case and punctuation are ignored, and every word must be in the title. Matching dropped shows are shown too.

### Changed

- The long explanation of the file format and the example file in Settings → Data are replaced by a short text and a link to the file format on GitHub, for the version you have installed.

### Removed

- **Test Plex** in Settings. It only made a search, which Plex answers even without a valid sign-in, so it could not show whether the sign-in works. It is still in debug builds.

## [0.3.0] - 2026-11-29

### Added

- **Save report** and **Share report** on the result of an import save or share a JSON report: every entry that could not be read and why, every name that was not found with the closest search results, and every name that was found. Useful for fixing an import file, alone or with an AI assistant.
- [docs/IMPORT_WITH_AI.md](docs/IMPORT_WITH_AI.md): a ready-made prompt for converting another app's export into an import file with an AI assistant.

### Changed

- Pulling down to refresh and the automatic refresh skip finished and cancelled anime, whose episodes no longer change. Cancelled anime are now also shown as ended. This keeps AniList's rate limit for the shows that still air. **Refresh all shows** in Settings still fetches every show and explains that it can take a few minutes.
- Anime entries in an import file that have only a `name` now match on every AniList title: English, romaji, native and synonyms, in that order. For example `Sousou no Frieren` now finds *Frieren: Beyond Journey's End*. Matching is still exact (ignoring case and punctuation), and the show keeps its usual title in the app. The AniList fallback of the Plex history import matches the same way.
- Tapping a search result follows the show and opens its page, so you can mark episodes right away. A show you already follow is just opened. The **Follow** button still only follows the show.
- Errors and short messages (for example "Signed in to Plex" or "Exported") are shown the same way everywhere: in a message at the bottom of the screen. Errors that can be retried get a **Try again** button. The result of an import is shown in a card next to the import button.

### Fixed

- Importing a long list with names only no longer reports names as not found because AniList's rate limit was reached. AniList requests now wait until AniList allows more, and the import shows how long it is waiting. This also applies to refreshing many anime at once and to the Plex history import.
- Pulling down to refresh, or pressing **Refresh all shows**, now tells you when the refresh failed. The automatic refresh at start stays quiet.
- An error when refreshing a show from its page is shown on that page, not on the Settings screen.

## [0.2.0] - 2026-11-29

### Added

- Release APKs are built and signed by GitHub Actions from a version tag. Each release lists the SHA-256 checksum of the APK.

### Changed

- The release APK is much smaller (about 3 MB instead of about 50 MB), because unused code and resources are removed with R8.
- The internal version code is now derived from the version number (0.1.0 is 100). Updating from 0.1.0 works as usual.

## [0.1.0] - 2026-11-26

First public release.

### Added

- Follow anime, looked up on AniList, and other series, looked up through Plex.
- Mark single episodes, a whole season or the next episode as seen.
- Three views of your list: Upcoming, Watch Next and My List.
- Drop a show you have given up on. It stays in My List but is no longer refreshed.
- Import of watch history from your own Plex Media Server.
- Export to a readable JSON file and additive import, including entries given by name only. See [docs/FILE_FORMAT.md](docs/FILE_FORMAT.md).
- Material 3 design with light and dark theme.
- English and Swedish, with a per-app language picker.
- The Plex sign-in token is stored encrypted with a key in the Android Keystore.

[Unreleased]: https://github.com/martin-lindelow/SerieusTracker/compare/v0.3.0...HEAD
[0.3.0]: https://github.com/martin-lindelow/SerieusTracker/releases/tag/v0.3.0
[0.2.0]: https://github.com/martin-lindelow/SerieusTracker/releases/tag/v0.2.0
[0.1.0]: https://github.com/martin-lindelow/SerieusTracker/releases/tag/v0.1.0
