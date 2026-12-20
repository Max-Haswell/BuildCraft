#!/usr/bin/env python3
"""
Renders the GitHub release body for BuildCraft-FakePlayers.

The structure follows the other mods of the fork:

    <intro>               - what the mod is, plus the two version numbers
    ### Внесённые изменения - table taken from CHANGELOG.md for this version
    ### Установка          - numbered steps with the exact jar names

Jar names carry the GTNH base version and the release number, so the renderer needs both:

    BuildCraft-v7.2.2-GTNH-v3-client.jar   (base, ours, flavor)

Usage:
    python3 tools/render_release_notes.py --version 7.2.2-1 --release 3 --output notes.md
"""
import argparse
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HASH_RE = re.compile(r'`([0-9a-f]{7,40})`')

INTRO = """**BuildCraft FakePlayers** — патч-форк BuildCraft {buildcraft} (GTNH, Minecraft 1.7.10, Forge 10.13.4.1614)
для гибридных серверов Cauldron / Thermos / Magma: машины действуют от лица игрока-владельца
и стреляют настоящими Bukkit-событиями, поэтому региональная защита (WorldGuard,
GriefPrevention) на них распространяется. Плюс набор анти-дюп / анти-краш исправлений.

{version_line}"""

INSTALL = """### Установка

1. Установите Minecraft 1.7.10 и совместимый Forge (сборка использует 10.13.4.1614).
   Базе BuildCraft {buildcraft} нужен установленный мод **CoFH Core** (`cofh.api`):
   в 7.1.x эти классы лежали внутри BuildCraft, в 7.2.x их даёт отдельный мод.
2. На **клиент** поместите {jar_bc_client} в папку `mods`{compat_client}.
3. На **сервер** поместите {jar_bc_server} в папку `mods` вместо клиентского jar{compat_server}.
4. Установите на сервер [EventHelper](https://github.com/Max-Haswell/EventHelper/releases)
   версии {eventhelper}. Клиентская сборка EventHelper не требует.
5. Удалите предыдущие версии BuildCraft (и buildcraft-compat) на клиенте и сервере, если они есть.

Сборки не взаимозаменяемы: серверный jar на клиенте и клиентский на сервере намеренно
останавливают загрузку с понятным сообщением. Настройки — `config/Events/BuildCraft.cfg`,
ключи из старой секции `general` переносятся автоматически."""

FOOTER = """Подробности: [`README.md`]({repo}/blob/{branch}/README.md) (конфиг, ограничения).
Полный список изменений по версиям: [`CHANGELOG.md`]({repo}/blob/{branch}/CHANGELOG.md)."""


def read(path):
    with open(path, encoding='utf-8') as handle:
        return handle.read()


def changelog_section(version):
    """Returns (summary, table rows) of the "## <version>" section of CHANGELOG.md."""
    path = os.path.join(ROOT, 'CHANGELOG.md')
    if not os.path.isfile(path):
        return '', []

    lines = read(path).splitlines()
    start = None
    for index, line in enumerate(lines):
        match = re.match(r'^##\s+(\S+)', line)
        if match and match.group(1) == version:
            start = index + 1
            break
    if start is None:
        return '', []

    section = []
    for line in lines[start:]:
        if line.startswith('## '):
            break
        section.append(line)

    summary_lines, rows = [], []
    for line in section:
        stripped = line.strip()
        if stripped.startswith('|'):
            # Pipes inside a cell are written as \| in CHANGELOG.md (GitHub tables need that),
            # so split on the unescaped ones only and keep the escape in the output.
            cells = [cell.strip() for cell in re.split(r'(?<!\\)\|', stripped.strip('|'))]
            if not cells or not cells[0].isdigit():
                continue
            rows.append(cells)
        elif rows:
            continue
        elif stripped:
            summary_lines.append(stripped)

    return ' '.join(summary_lines), rows


def link_commits(cell, repo):
    def replace(match):
        sha = match.group(1)
        return '[`{0}`]({1}/commit/{0})'.format(sha, repo)

    return HASH_RE.sub(replace, cell)


def locked_versions():
    """Versions that were actually used, from lib/versions.lock written by the fetcher."""
    defaults = {
        'buildcraft': '7.2.2',
        'compat': '7.2.0',
        'eventhelper': '1.13.12',
        'notenoughitems': '2.9.35-GTNH',
        'codechickencore': '1.5.3',
    }
    for candidate in ('lib/versions.lock', 'dist/versions.lock', 'versions.lock'):
        path = os.path.join(ROOT, candidate)
        if os.path.isfile(path):
            try:
                with open(path, encoding='utf-8') as handle:
                    data = json.load(handle)
            except (OSError, ValueError):
                return defaults
            for key, source in (('compat', 'buildcraft-compat'),) + tuple(
                    (k, k) for k in ('buildcraft', 'eventhelper', 'notenoughitems', 'codechickencore')):
                entry = data.get(source)
                if entry and entry.get('version'):
                    defaults[key] = entry['version']
            return defaults
    return defaults


def render(version, repo, branch, release=None):
    summary, rows = changelog_section(version)

    versions = locked_versions()
    suffix = '-v{}'.format(release) if release else ''
    jar_bc = 'BuildCraft-v{}-GTNH{}-'.format(versions['buildcraft'], suffix)
    jar_compat = 'BuildCraft.Compat-v{}-GTNH{}-'.format(versions['compat'], suffix)

    # Two numbers side by side: "v7.2.2" is the GTNH release we are based on, "v3" is ours.
    version_line = 'Релиз: **v{}** · база GTNH: BuildCraft v{} · наш патч: {}'.format(
        release, versions['buildcraft'], version) if release else \
        'Версия: **{}** · BuildCraft {} · buildcraft-compat {}'.format(
            version, versions['buildcraft'], versions['compat'])

    parts = [INTRO.format(version_line=version_line, buildcraft=versions['buildcraft'],
                          compat=versions['compat'])]
    if summary:
        parts.append('> ' + summary)

    changes = ['### Внесённые изменения', '']
    if rows:
        changes.append('| # | Описание изменения | Коммит |')
        changes.append('|:--:|---|---|')
        for cells in rows:
            number = cells[0]
            description = cells[1] if len(cells) > 1 else ''
            commits = link_commits(cells[2], repo) if len(cells) > 2 else ''
            changes.append('| {} | {} | {} |'.format(number, description, commits))
    else:
        changes.append('В `CHANGELOG.md` нет секции для версии `{}`.'.format(version))
    parts.append('\n'.join(changes))

    parts.append(INSTALL.format(
        buildcraft=versions['buildcraft'],
        eventhelper=versions['eventhelper'],
        jar_bc_client='`' + jar_bc + 'client.jar`',
        jar_bc_server='`' + jar_bc + 'server.jar`',
        compat_client=' (и `' + jar_compat + 'client.jar`, если нужен модуль для NEI)',
        compat_server=' (и `' + jar_compat + 'server.jar`)',
    ))
    parts.append(FOOTER.format(repo=repo, branch=branch))
    return '\n\n'.join(parts) + '\n'


def detect_repo():
    if os.environ.get('GITHUB_REPOSITORY'):
        return 'https://github.com/' + os.environ['GITHUB_REPOSITORY']
    try:
        url = subprocess.check_output(['git', 'remote', 'get-url', 'origin'], cwd=ROOT, text=True).strip()
    except (subprocess.CalledProcessError, FileNotFoundError):
        return 'https://github.com/Max-Haswell/BuildCraft'
    match = re.search(r'github\.com[:/](.+?)(?:\.git)?$', url)
    return 'https://github.com/' + match.group(1) if match else url


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--version', required=True, help='version without the leading v, e.g. 7.2.2-1')
    parser.add_argument('--release', default=None, help='running release number, e.g. 3 for v3')
    parser.add_argument('--output', help='write to this file instead of stdout')
    parser.add_argument('--repo', default=None, help='repository URL used for commit links')
    parser.add_argument('--branch', default=None, help='branch used for source links')
    args = parser.parse_args()

    repo = (args.repo or detect_repo()).rstrip('/')
    branch = args.branch or os.environ.get('GITHUB_REF_NAME') or 'arena/30280bb6-buildcraft'
    notes = render(args.version, repo, branch, release=args.release)

    if args.output:
        with open(args.output, 'w', encoding='utf-8') as handle:
            handle.write(notes)
        print('Wrote ' + args.output)
    else:
        sys.stdout.write(notes)
    return 0


if __name__ == '__main__':
    sys.exit(main())
