# Product north star

Make it easy to start a short movement session every day from a familiar cue, such as opening the app after breakfast. When weighing a UX change, favor fewer decisions and actions between opening the app and starting the routine. [Make the first step easy](https://jamesclear.com/how-to-stop-procrastinating) · [Repeat in a consistent context](https://doi.org/10.1002/ejsp.674)

- Give the user a routine with a sensible default. Keep browsing and choosing a different routine optional. On TV, opening the app from the focused launcher tile starts a routine for the current time of day with one press of OK.
- Make controls respond visibly to deliberate choices and focus the obvious next action. On TV, highlight modes as the user moves focus and update the routine when they confirm a different mode. Focus **Play** so the next OK starts the displayed video.
- Keep recovery simple. Let users return to the routine they were watching and replay it without finding it again. When opening the player fails, make retrying the selected routine easy.
- Test the everyday path from the user's real entry point. Count the actions and decisions before playback. For TV changes, use the D-pad on the target device and also check what happens when the user interrupts playback or changes their mind.

## Catalog curation

- Read [README.md](README.md) before changing the catalog, especially [Synchronize metadata explicitly](README.md#synchronize-metadata-explicitly) before running synchronization. Edit video URLs and mode assignments only in `videos.json`, grouped by the creator's YouTube handle.
- Use the creator's title, description and playlist context to assign one or more of `morning`, `day` and `night`. Include stretching as well as mobility and general exercise. Morning sessions belong to `morning`; work or desk breaks belong to `day`; general routines suitable for either can use both. Use `night` for evening wind-down and bedtime routines.
- Prefer follow-along videos with a complete published runtime of at most 10 minutes, including intro and outro. This is editorial guidance. Longer videos can be included when requested; keep them as ordinary entries without ID-specific exceptions or application duration caps.
- Preserve original titles, creator names and runtimes returned by yt-dlp. Do not estimate runtime from a title or manually invent missing metadata. Fetch missing records with `npm run sync:videos`; use `npm run sync:videos -- --refresh` only for an intentional full refresh.
- Keep `video-metadata.json` in Git. After changing the list, synchronize metadata, run `npm run check:videos`, `npm run check:js`, `npm test` and `npm run build`. Run `npm run test:e2e` after frontend, navigation, build-path or playback changes.
- Before reporting a catalog change complete, inspect the diff of `videos.json` and `video-metadata.json` and confirm that `npm run check:videos` passes for the updated list, including every added video. If synchronization fails or yt-dlp is unavailable, report the blocker without manually filling the cache. Report failed or skipped required checks explicitly; do not report completion while a required check remains unverified or failing.
- Treat a playlist import as a one-time selection of explicit video URLs. Flat playlist entries can contain translated titles: use them to select URLs, then populate the cache through full per-video synchronization without a forced language preference. Record the source, selection rule, counts and skipped entries in `docs/`. Metadata refresh must not silently add playlist uploads.
- Edit frontend source in `src/`. Publish generated `dist/`; preserve clean morning/day/night URLs and relative paths that work below a GitHub Pages repository prefix.

## Android TV

- Before implementing a playback change, show the simplest verified flow using the apps already installed on the TV. If a proposed option requires another app, a custom build, or a change to the player's global settings, explain the impact in the plan and get explicit approval for that option before implementing it.
- For Android changes, use [Build and install](docs/android-tv.md#build-and-install) and follow the relevant [device checks](docs/android-tv.md#verify-on-the-tv). Launcher artwork and D-pad behavior need verification on the target TV.

### Android releases

- Start a release only on explicit request. APK releases are for changes to the installed app. Catalog updates reach the TV through Pages.
- Increase `versionCode` and set `versionName` in [the Android build config](android/app/build.gradle.kts). Keep the app ID and release certificate. Immediately before dispatching, verify that the intended commit is the tip of `main` on GitHub and that Android CI passed for that SHA.
- Run [`just release`](justfile) and verify that the expected tag has a signed `daily-movement.apk`. Follow [Publish a new APK](docs/android-tv.md#publish-a-new-apk) for verification and recovery.
