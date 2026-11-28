## Release vX.Y.Z

<!-- Open this PR with ?template=release.md. Release steps: CONTRIBUTING.md#releases-maintainers -->

- [ ] `appVersionName` in `app/build.gradle.kts` is `X.Y.Z`
- [ ] `CHANGELOG.md`: `## [Unreleased]` is renamed to `## [X.Y.Z] - YYYY-MM-DD`, with a new empty `## [Unreleased]` above it
- [ ] The compare links at the bottom of `CHANGELOG.md` are updated
- [ ] The release build is tested on a device (upgrade from the previous version, Plex, AniList, export/import)
- [ ] Nothing else is included in this PR

After merge: tag the merge commit on `master` with `vX.Y.Z` and push the tag.