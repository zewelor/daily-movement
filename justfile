default:
    @just --list

# Publish the Android version on main and wait for its GitHub Actions run.
release:
    #!/usr/bin/env bash
    set -euo pipefail

    repo=zewelor/daily-movement
    run_url=$(env -u GH_FORCE_TTY gh workflow run android.yml --repo "$repo" --ref main -f publish_android=true)
    run_id=${run_url##*/}
    if [[ ! "$run_id" =~ ^[0-9]+$ ]]; then
        echo "Dispatch sent. Find the Android TV run in GitHub Actions before retrying." >&2
        exit 1
    fi

    printf '%s\n' "$run_url"
    gh run watch "$run_id" --repo "$repo" --compact --exit-status
