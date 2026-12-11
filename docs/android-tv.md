# Daily Movement on Android TV

Open **Daily Movement** from the TV launcher. It picks a Morning routine before 11:00 on the TV clock and a Daytime routine at or after 11:00. SmartTube Stable is preferred when both editions are installed.

Select **Morning** or **Daytime** to see a routine from that mode. The picker draws a different video when one is available and focuses **Play** so the next OK starts it. Its YouTube thumbnail appears above the title when available.

Press **BACK** in SmartTube to return to the routine. **Next routine** draws a new session and plays it. **Repeat** replays the displayed session from each video's configured start time or the first second by default. Press **BACK** again to exit. If Android cannot open the player, **Retry** opens the same session and **Exit** closes the app.

With [SmartTube for Daily Movement](#build-the-smarttube-companion) installed, a routine shorter than five minutes gets a second video when a different routine in the same mode brings the session to six to ten minutes. The app counts from each video's playback start. One press of **OK** starts the session, the second video starts automatically, and the player closes at the end. **BACK** during playback cancels the rest of the session. Standard SmartTube Stable and Beta play individual routines.

The picker starts with its last validated download or the bundled snapshot. It refreshes [the published catalog](https://zewelor.github.io/daily-movement/catalog.json) in the background. Once a refresh succeeds, future draws use the new catalog. Publishing an exercise-list update to Pages is enough to update the catalog on TV.

## Build and install

Use Node, Docker and ADB. Run these commands from the repository root with rootless Docker, as in the VBAN setup. The first run downloads the pinned SDK 36 image, the Gradle distribution and its dependencies.

```sh
npm run build -- --catalog-only
gradle_cache="$HOME/.cache/daily-movement/gradle"
mkdir -p "$gradle_cache"
docker run --rm --user 0:0 \
  --env GRADLE_USER_HOME=/gradle-cache --env ANDROID_USER_HOME=/gradle-cache/android \
  --volume "$gradle_cache:/gradle-cache" --volume "$PWD:/workspace" \
  --workdir /workspace/android "$(cat android/sdk-image.txt)" \
  ./gradlew --no-daemon :app:check :app:assembleDebug :app:assembleRelease
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
```

The debug app is **Daily Movement (test)**, with a **TEST** badge on the launcher tile, package `app.dailymovement.test`, and URI scheme `daily-movement-test`. Keep its local Gradle cache for repeat installs signed by the same debug key.

### Build the SmartTube companion

The [patch](../android/smarttube/32.80-play-session.patch) is based on SmartTube Stable 32.80 at `41fbc7c60ee28e6f13cee74ff630dac6df2724bf`. The companion uses package `org.smarttube.dailymovement` and runs alongside SmartTube Stable or Beta. It receives both video IDs and start times together and closes when the second video ends.

With JDK 17, Android SDK Platform 34 and Build-Tools 30.0.3, run these commands from the Daily Movement repository root.

```sh
git clone --branch 32.80s --recurse-submodules https://github.com/yuliskov/SmartTube.git ../daily-movement-smarttube
git -C ../daily-movement-smarttube apply --ignore-space-change "$PWD/android/smarttube/32.80-play-session.patch"
cd ../daily-movement-smarttube
./gradlew :smarttubetv:assembleStstableDebug
```

Install the debug APK for the TV's ABI from `smarttubetv/build/outputs/apk/ststable/debug/` using `adb install -r`. Test with the Daily Movement debug app.

## Release artifacts and updates

Download `daily-movement.apk` from the [latest GitHub Release](https://github.com/zewelor/daily-movement/releases/latest). Install SmartTube on the TV for playback. Install or replace Daily Movement from a computer connected to the TV with `adb install -r daily-movement.apk`.

Use the Daily Movement PKCS12 keystore with alias `release` and the certificate of the existing installation. Keep the original file and password in private storage and back them up together. In GitHub, create the `android-release` environment, allow only the `main` branch to deploy to it, and add its environment secrets `RELEASE_KEYSTORE_BASE64` and `RELEASE_KEYSTORE_PASSWORD`. The signing job receives the unsigned APK from the same run and uses the SDK pin from a fresh checkout. Android CI produces the `daily-movement-test` artifact. [Android TV workflow](../.github/workflows/android.yml) · [GitHub environment branch rules](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments#deployment-branches-and-tags)

To sign a local Gradle release build with the same key, use the SDK image's `apksigner` as the workflow does. Mount only the keystore and its password file read-only for the signing step. `apksigner verify --print-certs daily-movement.apk` reports the release certificate fingerprint.

## Publish a new APK

Increase `versionCode` and update `versionName` in [the Android build config](../android/app/build.gradle.kts). Keep app ID `app.dailymovement` and the same release certificate across builds. Push the version to `main`. Immediately before dispatching, confirm that the tip of `main` on GitHub is the intended commit and that Android CI passed for that SHA. GitHub selects the tip of `main` at dispatch time.

With `just` and GitHub CLI 2.87.0 or later authenticated with write access to this repository, run `just release` from the repository root. It dispatches the Android TV workflow on `main` with APK publication enabled, prints the run link, and waits for the result. In the GitHub UI, the equivalent is **Actions → Android TV → Run workflow** on `main` with **Publish a signed Android TV APK to GitHub Releases** enabled.

Verify that the `v<versionName>` release points to the intended commit and contains `daily-movement.apk`. Before installing it over an existing copy, compare the signer using `apksigner verify --print-certs`.

If monitoring is interrupted, reopen the run link to check its outcome. If the command reports a dispatch without a link, find the run in GitHub Actions before retrying. If the tag was created but publication failed, check that it points to the failed run's commit. Use that run's `daily-movement-release` artifact to finish the release for the existing tag. Keep published tags and APKs intact.

## Verify on the TV

Run `adb devices -l` and use `adb -s <serial>` to target the TV. Use the checks relevant to the change.

For layout inspection and screenshots, install the latest [Android CLI](../mise.toml) with `mise install android-cli`. Run it through `mise exec -- android`, for example `mise exec -- android layout --device=<serial>`.

- **Launcher artwork** — View the HOME tile focused and unfocused. Check that the entire mark and app name are visible, then press OK to confirm the tile launches the app.
- **Picker layout** — Use the D-pad to reach and activate the intended controls. Check a long title with larger system text and confirm the mode controls remain reachable. Restore the original text scale after the test.
- **Mode switch** — Open a picker link. Confirm **Play** is focused. Move focus to the other mode and check that the card changes when you press OK. Confirm the new routine belongs to that mode and **Play** has focus. Press OK again to play the displayed routine. After BACK, check that **Repeat** plays the same video.
- **Playback and links** — Start playback from HOME. One BACK should restore the selected routine and focus **Next routine** when available. A second BACK should exit. For link changes, try all six [deep links](#deep-links) with ADB and confirm whether each opens the picker or starts playback.
- **Two-video sessions** — With the companion installed, start a short routine from the TV launcher with one OK. Verify that the second video starts automatically and the picker returns after it ends. Use **Repeat** to replay the same pair. Show the SmartTube playback controls during the first video, then press BACK once. Verify the picker returns and the second video never starts. Repeat the Back check with the controls hidden. Open a longer routine and check single-video playback.
- **Home Assistant** — When the integration is in scope, run the [Home Assistant action](#deep-links) in Home Assistant and confirm playback on the TV. Record this result separately from the ADB link checks.

Record which checks passed on the target TV and which could not be verified.

## Deep links

| Mode | Open the picker | Open and play |
| --- | --- | --- |
| TV clock | `daily-movement://auto` | `daily-movement://auto/play` |
| Morning | `daily-movement://morning` | `daily-movement://morning/play` |
| Daytime | `daily-movement://day` | `daily-movement://day/play` |

```sh
adb shell am start -W -a android.intent.action.VIEW -d 'daily-movement://auto/play'
```

The Home Assistant Android TV Remote action for the MEOBox is the following. [Android TV Remote documentation](https://www.home-assistant.io/integrations/androidtv_remote/)

```yaml
action: remote.turn_on
target:
  entity_id: remote.meobox_4k_dv8985
data:
  activity: daily-movement://auto/play
```

## SmartTube behavior on MEOBox

On the MEOBox running Android 12, BACK returned to the probe after cold and warm starts in Stable 32.80 and Beta 32.93. Reopening the icon after HOME delivered a fresh launcher intent. The probe used Android D-pad key events through ADB and left the SmartTube player-only and force-exit settings as found. Beta was tested in a fresh installation.

Stable resumed the saved position for both a plain link and `t=0s`. A positive `t=1s` requests playback from the first second. Without a per-video finish instruction, Stable started a suggested video after the routine. With `finish_on_ended=true`, both editions closed playback at the natural end and restored the probe. [SmartTube intent parameters](https://github.com/yuliskov/SmartTube/blob/master/common/src/main/java/com/liskovsoft/smartyoutubetv2/common/utils/IntentExtractor.java)

The locally signed APK upgraded from version code 1 to 2 on the MEOBox with the same certificate and first-install time. The device accepted all six links. The D-pad checks covered focus on return, Repeat, changing the next mode, drawing a different routine, exiting with BACK, Beta fallback, and Retry/Exit when both players were unavailable.
