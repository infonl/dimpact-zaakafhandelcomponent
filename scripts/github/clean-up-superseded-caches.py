#!/usr/bin/env python3
#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#
"""Delete the GitHub Actions cache entries that a newer entry has replaced.

  (no mode)  dry run: list the entries that would be deleted, change nothing
  --apply    delete them

The repository has 10 GB of Actions cache. When it is full, GitHub evicts the least recently used entries, also ones
that a job still restores. These families write a new entry per day, per commit or per Gradle dependency set, and a
job restores only the newest one:

  cache-trivy-<date>                        the newest entry
  codeql-overlay-base-database-...-<sha>-.. the newest entry per language
  jest-transform-<os>-shard-<n>-...         the newest entry per shard
  gradle-dependencies-v2-*, gradle-transforms-v2-*
                                            the entries that were restored in the 24 hours before the newest restore of
                                            the family, so that nothing expires over a weekend without builds

Entries are compared within the same Git ref only. The entries of a pull request are deleted when it closes.

Needs the GitHub CLI (gh). --apply needs a token with 'actions: write'.
"""
import argparse
import json
import re
import subprocess
from collections import defaultdict
from datetime import datetime, timedelta

REPOSITORY = "infonl/dimpact-zaakafhandelcomponent"
GRADLE_STALE_AFTER = timedelta(hours=24)

KEEP_NEWEST_FAMILIES = [
    re.compile(r"^(cache-trivy)-\d{4}-\d{2}-\d{2}$"),
    re.compile(r"^(codeql-overlay-base-database-\d+-[0-9a-f]+-[a-z-]+?)-\d+\.\d+\.\d+-[0-9a-f]{40}-"),
    re.compile(r"^(jest-transform-[^-]+-shard-\d+)-"),
]
GRADLE_FAMILIES = re.compile(r"^(gradle-dependencies-v2|gradle-transforms-v2)-")


def list_caches() -> list[dict]:
    output = subprocess.run(
        ["gh", "api", "--paginate", f"repos/{REPOSITORY}/actions/caches?per_page=100", "--jq", ".actions_caches[]"],
        check=True,
        capture_output=True,
        text=True,
    ).stdout
    return [json.loads(line) for line in output.splitlines() if line]


def timestamp(value: str) -> datetime:
    return datetime.fromisoformat(value.replace("Z", "+00:00"))


def superseded(caches: list[dict]) -> list[dict]:
    newest_first = defaultdict(list)
    gradle_families = defaultdict(list)
    for cache in caches:
        for family in KEEP_NEWEST_FAMILIES:
            match = family.match(cache["key"])
            if match:
                newest_first[(cache["ref"], match[1])].append(cache)
                break
        else:
            match = GRADLE_FAMILIES.match(cache["key"])
            if match:
                gradle_families[(cache["ref"], match[1])].append(cache)

    to_delete = []
    for entries in newest_first.values():
        entries.sort(key=lambda cache: timestamp(cache["created_at"]), reverse=True)
        to_delete += entries[1:]
    for entries in gradle_families.values():
        last_restore = max(timestamp(cache["last_accessed_at"]) for cache in entries)
        to_delete += [
            cache for cache in entries if timestamp(cache["last_accessed_at"]) < last_restore - GRADLE_STALE_AFTER
        ]
    return to_delete


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--apply", action="store_true", help="delete the superseded entries")
    arguments = parser.parse_args()

    caches = list_caches()
    to_delete = superseded(caches)
    total_size = sum(cache["size_in_bytes"] for cache in caches)
    deleted_size = sum(cache["size_in_bytes"] for cache in to_delete)
    for cache in sorted(to_delete, key=lambda cache: (cache["ref"], cache["key"])):
        print(f"{cache['size_in_bytes'] / 2**20:7.0f} MB  {cache['ref']}  {cache['key']}")
        if arguments.apply:
            subprocess.run(["gh", "api", "-X", "DELETE", f"repos/{REPOSITORY}/actions/caches/{cache['id']}"], check=True)
    verb = "Deleted" if arguments.apply else "Would delete"
    print(
        f"{verb} {len(to_delete)} of {len(caches)} entries, "
        f"{deleted_size / 2**30:.2f} of {total_size / 2**30:.2f} GB"
    )


if __name__ == "__main__":
    main()
