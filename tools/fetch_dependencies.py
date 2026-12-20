#!/usr/bin/env python3
"""
Keeps the jars in lib/ up to date.

Runs before every build (CI does it before the Gradle step, so releases always use fresh
upstream versions) and prints a table with "local version / newest available version".

What it does:

1. reads tools/dependencies.json;
2. asks the repositories for their version list (maven-metadata.xml on the GTNH nexus,
   GitHub releases for EventHelper);
3. downloads the artifacts that are missing or outdated into lib/ with canonical names,
   for example lib/BuildCraft-7.1.23.jar and lib/BuildCraft-7.1.23-dev.jar;
4. removes superseded jars of the same artifact and any CodeChickenLib jars (the GTNH
   CodeChickenCore ships them inside its own jar);
5. writes lib/versions.lock, which is used by tools/render_release_notes.py.

Exit codes: 0 - everything is in place, 1 - a required artifact is missing/unreachable.

Usage:
    python3 tools/fetch_dependencies.py              # update everything
    python3 tools/fetch_dependencies.py --check      # only report, do not download
    python3 tools/fetch_dependencies.py --only buildcraft,eventhelper
"""
import argparse
import json
import os
import re
import sys
import urllib.error
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LIB = os.path.join(ROOT, 'lib')
CONFIG = os.path.join(ROOT, 'tools', 'dependencies.json')
LOCK = os.path.join(LIB, 'versions.lock')
USER_AGENT = 'BuildCraft-FakePlayers-dependency-fetcher'
PRERELEASE = re.compile(r'-(pre|alpha|beta|rc)', re.I)


def log(message):
    print('[deps] ' + message, flush=True)


def http_get(url, token=None, binary=False):
    request = urllib.request.Request(url, headers={'User-Agent': USER_AGENT})
    if token:
        request.add_header('Authorization', 'Bearer ' + token)
    with urllib.request.urlopen(request, timeout=120) as response:
        data = response.read()
    return data if binary else data.decode('utf-8', 'replace')


def version_key(version):
    """Sortable key: numeric parts first, pre-releases before the matching release."""
    core, _, suffix = version.partition('-')
    parts = []
    for piece in core.split('.'):
        digits = re.match(r'\d+', piece)
        parts.append(int(digits.group(0)) if digits else 0)
    while len(parts) < 4:
        parts.append(0)
    return (parts, 0 if suffix else 1, suffix)


def maven_versions(base_url, group, artifact):
    url = '{}{}/{}/maven-metadata.xml'.format(
        base_url if base_url.endswith('/') else base_url + '/',
        group.replace('.', '/'), artifact)
    xml = http_get(url)
    return re.findall(r'<version>([^<]+)</version>', xml)


def maven_url(base_url, group, artifact, version, classifier):
    path = '{}/{}/{}/{}-{}{}.jar'.format(
        group.replace('.', '/'), artifact, version, artifact, version, classifier)
    return (base_url if base_url.endswith('/') else base_url + '/') + path


def github_release(repository, token=None):
    api = 'https://api.github.com/repos/{}/releases/latest'.format(repository)
    release = json.loads(http_get(api, token))
    return release['tag_name'].lstrip('v'), release['assets']


def pick_version(versions, line, mode, pinned):
    matching = [v for v in versions if re.search(line, v)] if line else list(versions)
    if not matching:
        return None, None
    stable = [v for v in matching if not PRERELEASE.search(v)] or matching
    newest = max(stable, key=version_key)
    if mode == 'pinned' and pinned:
        return pinned, newest
    return newest, newest


def download(url, path, token=None):
    data = http_get(url, token, binary=True)
    if not data:
        raise RuntimeError('empty response for ' + url)
    tmp = path + '.part'
    with open(tmp, 'wb') as handle:
        handle.write(data)
    os.replace(tmp, path)
    log('  downloaded {} ({} KiB)'.format(os.path.basename(path), len(data) // 1024))
    return len(data)


def cleanup(target, keep):
    """Removes jar versions of the same artifact that this run did not produce.

    Sources jars are kept: they are only used for reading upstream code and are not
    republished for every release.
    """
    kept = {os.path.basename(path) for path in keep}
    for name in sorted(os.listdir(LIB)):
        if name in kept or name.endswith('-sources.jar') or not name.endswith('.jar'):
            continue
        # "BuildCraft-" must not match "BuildCraftCompat-...", hence the trailing dash.
        if name.startswith(target + '-'):
            os.remove(os.path.join(LIB, name))
            log('  removed stale ' + name)


def update_maven(spec, base_urls, args, token):
    for base_url in base_urls:
        try:
            versions = maven_versions(base_url, spec['group'], spec['artifact'])
            if versions:
                break
        except (urllib.error.URLError, urllib.error.HTTPError) as error:
            log('  {} is unreachable ({}), trying the next repository'.format(base_url, error))
            versions = []
    else:
        versions = []

    if not versions:
        return None, 'no versions found in any repository'

    version, newest = pick_version(versions, spec.get('line'), spec.get('mode', 'latest'),
                                   spec.get('version'))
    if version is None:
        return None, 'nothing matches line {!r}'.format(spec.get('line'))

    files = []
    for classifier in spec.get('classifiers', ['-dev']):
        name = '{}-{}{}.jar'.format(spec['target'], version, classifier)
        path = os.path.join(LIB, name)
        files.append(path)
        if os.path.isfile(path):
            log('  {} is up to date'.format(name))
            continue
        if args.check:
            log('  {} is missing (would download)'.format(name))
            continue
        url = maven_url(base_urls[0], spec['group'], spec['artifact'], version, classifier)
        try:
            download(url, path)
        except urllib.error.HTTPError as error:
            if error.code == 404:
                log('  {} is not published, skipping'.format(name))
                files.remove(path)
                continue
            if spec.get('required'):
                raise
            log('  {} could not be downloaded ({})'.format(name, error))
            files.remove(path)

    if not args.check:
        cleanup(spec['target'], files)

    return {'version': version, 'newest': newest, 'files': files}, None


def update_github(spec, token, args):
    try:
        version, assets = github_release(spec['repository'], token)
    except urllib.error.HTTPError as error:
        return None, 'GitHub API error: {}'.format(error)

    files = []
    for pattern in spec.get('asset_patterns', ['-dev.jar']):
        asset = next((a for a in assets if a['name'].endswith(pattern)), None)
        if asset is None:
            continue
        name = '{}-{}{}'.format(spec['target'], version, pattern)
        path = os.path.join(LIB, name)
        files.append(path)
        if os.path.isfile(path):
            log('  {} is up to date'.format(name))
            continue
        if args.check:
            log('  {} is missing (would download)'.format(name))
            continue
        download(asset['browser_download_url'], path, token)

    if not files:
        return None, 'no matching assets in release ' + version

    if not args.check:
        cleanup(spec['target'], files)

    return {'version': version, 'newest': version, 'files': files}, None


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check', action='store_true', help='report only, download nothing')
    parser.add_argument('--only', default=None, help='comma separated artifact ids')
    parser.add_argument('--json', action='store_true', help='print the result as JSON')
    parser.add_argument('--latest', action='store_true',
                        help='ignore "pinned" and take the newest version in the line')
    parser.add_argument('--line', default=None,
                        help='override the version line regex, e.g. "^7\\." for all 7.x')
    args = parser.parse_args()

    with open(CONFIG, encoding='utf-8') as handle:
        config = json.load(handle)

    token = os.environ.get('GITHUB_TOKEN') or os.environ.get('GH_TOKEN')
    base_urls = config.get('maven_repositories') or ['https://nexus.gtnewhorizons.com/repository/public/']
    only = {part.strip() for part in args.only.split(',')} if args.only else None

    os.makedirs(LIB, exist_ok=True)
    result = {}
    problems = []

    for spec in config['artifacts']:
        if only and spec['id'] not in only:
            continue
        if args.latest:
            spec = dict(spec, mode='latest')
        if args.line:
            spec = dict(spec, line=args.line)

        log('{} ({})'.format(spec['id'], spec.get('note', spec.get('artifact', ''))))
        try:
            if spec.get('source') == 'github':
                entry, error = update_github(spec, token, args)
            else:
                entry, error = update_maven(spec, base_urls, args, token)
        except Exception as failure:  # noqa: BLE001 - the message is what matters
            entry, error = None, str(failure)

        if entry is None:
            message = '{}: {}'.format(spec['id'], error)
            if spec.get('required'):
                problems.append(message)
                log('  ERROR ' + message)
            else:
                log('  skipped: ' + message)
            continue

        entry['mode'] = spec.get('mode', 'latest')
        entry['note'] = spec.get('note', '')
        result[spec['id']] = entry
        flag = '' if entry['newest'] == entry['version'] else '  (newest available: {})'.format(entry['newest'])
        log('  -> {}{}'.format(entry['version'], flag))

    if not args.check:
        with open(LOCK, 'w', encoding='utf-8') as handle:
            json.dump(result, handle, indent=2, sort_keys=True)
            handle.write('\n')
        log('wrote ' + os.path.relpath(LOCK, ROOT))

    if args.json:
        print(json.dumps(result, indent=2, sort_keys=True))

    if problems:
        print('\nUnresolved required dependencies:')
        for problem in problems:
            print('  - ' + problem)
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main())
