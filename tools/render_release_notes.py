#!/usr/bin/env python3
"""
Renders the GitHub release body for BuildCraft-FakePlayers.

The structure follows the other mods of the fork (see CHANGELOG.md):

    <intro>
    ### Файлы релиза      - table with the four jars
    ### Внесённые изменения - table taken from CHANGELOG.md for this version
    ### Установка          - numbered steps
    ### Проверка загрузки   - short list of what to look for in the log

Usage:
    python3 tools/render_release_notes.py --version 7.2.2-1 --output notes.md
"""
import argparse
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HASH_RE = re.compile(r'`([0-9a-f]{7,40})`')

INTRO = """**BuildCraft-FakePlayers** — патч-форк BuildCraft {buildcraft} (Minecraft 1.7.10, Forge 10.13.4.1614)
для гибридных серверов Cauldron / Thermos / Magma: машины действуют от лица игрока-владельца
и стреляют настоящими Bukkit-событиями, поэтому региональная защита (WorldGuard,
GriefPrevention) на них распространяется. Плюс набор анти-дюп / анти-краш исправлений.

{version_line}"""

FILES = """### Файлы релиза

| Файл | Куда ставить | EventHelper | Защита регионов |
|---|---|---|---|
| `BuildCraft-FakePlayers-{version}-server.jar` | гибридный сервер | **нужен** | да |
| `BuildCraft-FakePlayers-{version}-client.jar` | клиент, одиночная игра | не нужен | нет (остальные исправления работают) |
| `BuildCraft-Compat-FakePlayers-{version}-server.jar` | гибридный сервер | через BuildCraft | да |
| `BuildCraft-Compat-FakePlayers-{version}-client.jar` | клиент | не нужен | нет |

Каждый jar — **полная замена** соответствующего стокового jar (внутри ассеты, `mcmod.info`
и все остальные классы), ставить поверх ничего не нужно."""

INSTALL = """### Установка

1. Установите Minecraft 1.7.10 и совместимый Forge (сборка использует 10.13.4.1614).
   База BuildCraft {buildcraft} требует установленный мод **CoFH Core** (`cofh.api`):
   в 7.1.x эти классы лежали внутри BuildCraft, в 7.2.x их даёт отдельный мод.
2. Удалите из `mods/` стоковые `buildcraft-{buildcraft}.jar` и `buildcraft-compat-{compat}.jar`, если они стоят.
3. На **сервер** положите в `mods/`: `EventHelper-v{eventhelper}.jar`,
   `BuildCraft-FakePlayers-{version}-server.jar`, при необходимости
   `BuildCraft-Compat-FakePlayers-{version}-server.jar`.
4. На **клиент** положите в `mods/`: `BuildCraft-FakePlayers-{version}-client.jar`,
   при необходимости `BuildCraft-Compat-FakePlayers-{version}-client.jar`.
   EventHelper клиентской сборке не нужен.
5. Не смешивайте сборки: серверный jar на клиенте и клиентский на сервере намеренно
   останавливают загрузку с понятным сообщением.
6. Настройки — `config/Events/BuildCraft.cfg`; ключи из старой секции `general`
   переносятся автоматически при первом запуске.

### Проверка после запуска

* в логе сервера есть строка `BuildCraft server flavor enabled: region protection through EventHelper`;
* в логе клиента нет упоминаний EventHelper;
* `NetworkUtils` не пишет предупреждений о превышении `other.maxPacketNbtSize`."""

FOOTER = """### Контрольные суммы

Файл `SHA256SUMS` приложен к релизу — проверка: `sha256sum -c SHA256SUMS`.

Подробности: [`README.md`]({repo}/blob/{branch}/README.md) (конфиг, ограничения) и
[`ANALYSIS.md`]({repo}/blob/{branch}/ANALYSIS.md) (исходный аудит).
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


DEPENDENCY_LABELS = {
    'buildcraft': 'BuildCraft (база для слияния)',
    'buildcraft-compat': 'buildcraft-compat (база для слияния)',
    'notenoughitems': 'NotEnoughItems',
    'codechickencore': 'CodeChickenCore',
    'eventhelper': 'EventHelper',
}


def dependency_table():
    """Renders lib/versions.lock (written by tools/fetch_dependencies.py) as a table."""
    for candidate in ('lib/versions.lock', 'dist/versions.lock', 'versions.lock'):
        path = os.path.join(ROOT, candidate)
        if os.path.isfile(path):
            break
    else:
        return ''

    try:
        with open(path, encoding='utf-8') as handle:
            data = json.load(handle)
    except (OSError, ValueError):
        return ''

    rows = ['| Компонент | Версия |', '|---|---|']
    for key in ('buildcraft', 'buildcraft-compat', 'notenoughitems', 'codechickencore', 'eventhelper'):
        entry = data.get(key)
        if not entry:
            continue
        version = entry.get('version', '?')
        if entry.get('newest') and entry['newest'] != version:
            version += ' (в upstream уже {})'.format(entry['newest'])
        rows.append('| {} | `{}` |'.format(DEPENDENCY_LABELS.get(key, key), version))
    if len(rows) == 2:
        return ''
    return '### Версии зависимостей\n\n' + '\n'.join(rows)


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
    # Releases are numbered separately from the mod version: the fork counts them as
    # "BuildCraft - v1", "BuildCraft - v2", ... while the jars keep the mod version.
    version_line = 'Версия: **{}** · BuildCraft {} · buildcraft-compat {}'.format(
        version, versions['buildcraft'], versions['compat'])
    if release:
        version_line = 'Релиз: **v{}** · {}'.format(release, version_line)

    parts = [INTRO.format(version_line=version_line, buildcraft=versions['buildcraft'],
                          compat=versions['compat'])]
    if summary:
        parts.append('> ' + summary)

    parts.append(FILES.format(version=version))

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

    dependencies = dependency_table()
    if dependencies:
        parts.append(dependencies)

    parts.append(INSTALL.format(version=version, buildcraft=versions['buildcraft'],
                                 compat=versions['compat'], eventhelper=versions['eventhelper']))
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
