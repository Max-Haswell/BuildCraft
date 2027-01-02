#!/usr/bin/env python3
"""Compose the body of a GitHub Release.

Usage:  python3 tools/release_notes.py <tag>          > notes.md
        python3 tools/release_notes.py --name <tag>    # the release name, e.g. v3

The release page always has the same two sections:

    1. "Внесённые изменения" - a table of changes: #, description, link to the commit.
       By default the table is generated from the git history between the previous
       version tag and <tag>. If release-notes/<tag>.md exists, its content is used
       instead (that is where a hand-written, grouped table lives).
    2. "Установка" - how to install the jars from the release.

Tags are named after the release number itself (v1, v2, v3 …). The name is still derived from the
tag's position among the fork's release tags, so an old-style tag (v1.0.4) maps to the same name as
its replacement (v5): the fifth release is "BuildCraft - v5" and ships "BuildCraft-v5.jar".

Environment: GITHUB_REPOSITORY (owner/repo) - defaults to Max-Haswell/BuildCraft.
"""

import os
import re
import subprocess
import sys

REPO = os.environ.get("GITHUB_REPOSITORY", "Max-Haswell/BuildCraft")
MC_VERSION = "1.7.10"
FORGE_VERSION = "10.13.4.1614"
MOD_JAR_PREFIX = "BuildCraft"
AUTO_LIMIT = 40  # never list the whole history on the page
FORK_TAG = re.compile(r"^v\d+(\.\d+)*$")  # fork releases are v1, v2 … (old tags: v1.0.0 …); upstream tags look like 7.1.24


def git(*args: str) -> str:
    return subprocess.check_output(["git", *args], text=True).strip()


def previous_tag(tag: str) -> str:
    """The highest version tag reachable from <tag>, excluding <tag> itself."""
    # The tag may not exist yet when the notes are previewed locally, so resolve it to a commit
    # first and fall back to HEAD.
    try:
        target = git("rev-parse", "--verify", "--quiet", tag + "^{commit}")
    except subprocess.CalledProcessError:
        target = "HEAD"

    try:
        tags = git("tag", "--sort=-v:refname", "--merged", target).splitlines()
    except subprocess.CalledProcessError:
        return ""
    for candidate in tags:
        if candidate and candidate != tag and FORK_TAG.match(candidate):
            return candidate
    return ""


def release_tags() -> list:
    """All fork release tags, ordered by version."""
    try:
        tags = git("tag", "--sort=v:refname").splitlines()
    except subprocess.CalledProcessError:
        return []
    return [candidate for candidate in tags if candidate and FORK_TAG.match(candidate)]


def release_name(tag: str) -> str:
    """The sequential name of the release: the tag's position among the release tags, v1-based."""
    tags = release_tags()
    if tag in tags:
        return f"v{tags.index(tag) + 1}"
    # The tag may not exist yet when the notes are previewed locally: assume it will be the next one.
    return f"v{len(tags) + 1}"


def commit_rows(tag: str, prev: str) -> list:
    revision_range = f"{prev}..{tag}" if prev else tag
    try:
        raw = git("log", "--no-merges", "--pretty=%h%x1f%H%x1f%s", revision_range)
    except subprocess.CalledProcessError:
        return []
    rows = []
    for line in raw.splitlines():
        short, full, subject = (line.split("\x1f", 2) + ["", ""])[:3]
        subject = subject.replace("|", "\\|").strip()
        if not subject:
            continue
        rows.append((subject, short, full))
    return rows[:AUTO_LIMIT]


def auto_table(tag: str, prev: str) -> str:
    rows = commit_rows(tag, prev)
    if not rows:
        return "_Коммиты для этого релиза не найдены._\n"

    out = ["| # | Описание изменений | Коммит |", "| --- | --- | --- |"]
    for number, (subject, short, full) in enumerate(rows, start=1):
        out.append(f"| {number} | {subject} | [{short}](https://github.com/{REPO}/commit/{full}) |")
    return "\n".join(out) + "\n"


def curated_notes(tag: str) -> str:
    """The hand-written table for <tag>: release-notes/<tag>.md, or release-notes/<release name>.md."""
    for candidate in (tag, release_name(tag)):
        path = os.path.join("release-notes", f"{candidate}.md")
        if os.path.exists(path):
            with open(path, encoding="utf-8") as handle:
                return handle.read().strip() + "\n"
    return ""


def install_section(tag: str) -> str:
    jar = f"{MOD_JAR_PREFIX}-{release_name(tag)}.jar"
    return f"""## Установка

1. Скачайте `{jar}` (раздел Assets ниже).
2. Поместите его в папку `mods/` профиля Minecraft {MC_VERSION} (Forge {FORGE_VERSION} или новее, Java 8).
3. Убедитесь, что в `mods/` лежит только один файл мода: `-dev`, `-sources` и `-api` — это
   вспомогательные артефакты для разработки, а не для игры.
"""


def main() -> int:
    if len(sys.argv) == 3 and sys.argv[1] == "--name":
        print(release_name(sys.argv[2]))
        return 0
    if len(sys.argv) != 2:
        print(__doc__, file=sys.stderr)
        return 2
    tag = sys.argv[1]
    prev = previous_tag(tag)

    body = ["## Внесённые изменения"]
    body.append("")
    curated = curated_notes(tag)
    body.append(curated if curated else auto_table(tag, prev))
    body.append("")
    body.append(install_section(tag))
    print("\n".join(body))
    return 0


if __name__ == "__main__":
    sys.exit(main())
