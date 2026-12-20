#!/usr/bin/env python3
"""
Prints lib/versions.lock (written by tools/fetch_dependencies.py) as a table.

Used by CI right after the fetch step, so the versions that went into a build are visible
in the job summary and as a check-run annotation without digging through the logs.
"""
import json
import os
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOCK = os.path.join(ROOT, 'lib', 'versions.lock')

LABELS = {
    'buildcraft': 'BuildCraft',
    'buildcraft-compat': 'buildcraft-compat',
    'notenoughitems': 'NotEnoughItems',
    'codechickencore': 'CodeChickenCore',
    'eventhelper': 'EventHelper',
}


def main():
    if not os.path.isfile(LOCK):
        print('lib/versions.lock is missing - run tools/fetch_dependencies.py first')
        return 1

    with open(LOCK, encoding='utf-8') as handle:
        data = json.load(handle)

    rows = ['| Компонент | Версия | Upstream |', '|---|---|---|']
    for key in sorted(data):
        entry = data[key]
        rows.append('| {} | `{}` | `{}` |'.format(
            LABELS.get(key, key), entry.get('version', '?'), entry.get('newest', '?')))
    table = '\n'.join(rows)
    print(table)

    summary = os.environ.get('GITHUB_STEP_SUMMARY')
    if summary:
        with open(summary, 'a', encoding='utf-8') as handle:
            handle.write('## Версии зависимостей\n\n' + table + '\n\n')

    annotation = '; '.join('{}={}'.format(LABELS.get(k, k), v.get('version', '?'))
                           for k, v in sorted(data.items()))
    print('::notice title=Зависимости::' + annotation)

    drifted = {k: v for k, v in data.items() if v.get('newest') and v['newest'] != v.get('version')}
    if drifted:
        print('::warning title=Есть версии новее::' + '; '.join(
            '{} закреплён на {}, upstream уже {}'.format(LABELS.get(k, k), v['version'], v['newest'])
            for k, v in sorted(drifted.items())))
    return 0


if __name__ == '__main__':
    sys.exit(main())
