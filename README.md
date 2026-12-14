# Daily Movement

A static follow-along exercise picker with morning, daytime and night modes. Every visit picks a channel with equal probability, then picks a video from that channel with equal probability. **Pick another** skips the selected video and is disabled when no other video matches the active filter. There are no accounts, workout logs, or saved history.

[Morning routines](https://zewelor.github.io/daily-movement/morning/) · [Daytime routines](https://zewelor.github.io/daily-movement/day/) · [Night routines](https://zewelor.github.io/daily-movement/night/)

The [Android TV app](docs/android-tv.md) uses the same catalog and opens routines in SmartTube. [Upgrade older APKs](docs/android-tv.md#night-compatibility) to keep receiving catalog updates.

## Edit the catalog

Edit **`videos.json`**. It is the only editorial list, grouped by YouTube channel:

```json
{
  "@julia.reppel": [
    {
      "url": "https://www.youtube.com/watch?v=pOqgrQ8BuyU",
      "modes": ["morning", "day"]
    }
  ]
}
```

Assign one or more modes per video (`morning`, `day`, `night`). Titles, authors and durations come from YouTube; keep them out of this list. The one-time playlist import and its skipped entries are documented in [docs/playlist-import.md](docs/playlist-import.md).

To start a routine at a specific chapter, add `startSeconds` to its entry in `videos.json`. Use a positive whole second before the end of the video. The catalog still shows the full published duration.

## Synchronize metadata explicitly

Node.js and [yt-dlp](https://github.com/yt-dlp/yt-dlp) on `PATH` are needed for synchronization. No media is downloaded and no npm packages are required.

```sh
npm run sync:videos             # fetch only missing records
npm run sync:videos -- --refresh # explicitly refresh every configured video
npm run check:videos            # validate list and metadata offline
```

`video-metadata.json` is a generated snapshot, committed to Git so a fresh checkout can build offline. Ordinary synchronization reuses existing records; editing mode assignments does not fetch metadata. Removing a video from the list prunes its metadata at the next synchronization. A failed fetch or invalid record leaves the previous cache unchanged and exits with an error.

Video durations must be positive numbers. The application accepts longer routines as ordinary entries; editorial guidance for choosing new videos lives in [AGENTS.md](AGENTS.md).

## Build and preview offline

```sh
npm run build
python3 -m http.server 8000 --directory dist
```

Open <http://localhost:8000/>. The site and installed web app use local time at entry. Morning starts at midnight, Day at 11:00 and Night at 20:00. The mode stays fixed during a session. Direct links to `morning/`, `day/` and `night/` override the clock. Mode links use normal navigation, so bookmarks and browser Back/Forward work. Each visit chooses a new random routine.

`npm run build` validates the list and cached metadata, then generates the complete site in `dist/`, including a single `catalog.json`. It never fetches YouTube. Missing or invalid metadata fails the build before replacing the previous output. Edit source files in `src/`; `dist/` is generated and ignored by Git.

## Static hosting and GitHub Pages

Publish the **contents of `dist/`** as the static site. The build emits `index.html`, `morning/index.html`, `day/index.html`, `night/index.html`, shared assets and `.nojekyll`. It needs no backend or server-side routing.

For a GitHub Pages project site, the URLs are `https://OWNER.github.io/REPOSITORY/morning/`, `https://OWNER.github.io/REPOSITORY/day/` and `https://OWNER.github.io/REPOSITORY/night/`. Relative links and asset URLs preserve the repository prefix. These are actual directories, so direct visits do not depend on a custom 404 fallback.

### Automatic GitHub Pages deployment

The [GitHub Pages workflow](.github/workflows/pages.yml) runs the web checks and deploys `dist/` from `main`. The [Android TV workflow](.github/workflows/android.yml) builds APKs independently. Changes to the shared catalog trigger both workflows.

To enable it:

1. Push this repository, including `.github/workflows/pages.yml`, to GitHub on `main`.
2. Open **Settings → Pages → Build and deployment** and select **GitHub Actions** as the source.
3. Run **Actions → GitHub Pages → Run workflow** on `main` for the first deployment, or push another application change. The completed deployment job shows the site URL.

After setup, application changes pushed to `main` publish automatically. The workflow uses the built-in `GITHUB_TOKEN`; no custom secrets, yt-dlp installation or metadata refresh are needed. It finishes an active deployment and keeps the latest pending run. Manual runs from other branches verify the build without publishing.

GitHub documents the required Pages setting in [Configuring a publishing source](https://docs.github.com/en/pages/getting-started-with-github-pages/configuring-a-publishing-source-for-your-github-pages-site).

Playback tries to start with sound. If the browser blocks autoplay, press Play in the YouTube player. Use the player's controls to adjust sound and captions. Ads or buffering can add time.

Daily Movement can be installed as a desktop web app using the browser's install option. The app opens in its own window; playing videos still requires an internet connection. Browser support and the location of the install option vary.

## Checks

```sh
npm run check:js
npm test
npm run test:e2e
```

Unit and CLI integration tests use Node's built-in test runner. End-to-end checks additionally need `agent-browser` and its Chrome installation; they build an isolated fixture, serve it under a repository prefix and exercise automatic time boundaries and all three mode URLs, channel filters, **Pick another**, navigation, and failure paths. Browser results are written to the temporary directory printed by the check. External YouTube requests are blocked during that test; it verifies the application and player integration with a controlled API, not playback availability of every catalog item.

The original 18 videos retain their metadata and historical source notes in [docs/catalog-sources.json](docs/catalog-sources.json).
