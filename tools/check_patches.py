#!/usr/bin/env python3
"""
Static checks for the BuildCraft-FakePlayers patch.

Runs without a JDK / Minecraft classpath, so it can be executed before the (slow) Gradle
build and inside CI: it verifies that the client/server split stays intact and that the
patch did not silently lose its hooks.

Exit code 0 - everything is fine, 1 - at least one check failed.
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

COMMON = os.path.join(ROOT, 'src', 'main', 'java')
SERVER = os.path.join(ROOT, 'src', 'server', 'java')
CLIENT = os.path.join(ROOT, 'src', 'client', 'java')
COMPAT = os.path.join(ROOT, 'src', 'compat', 'java')

failures = []


def fail(message):
    failures.append(message)


def java_files(*directories):
    for directory in directories:
        for base, _, files in os.walk(directory):
            for name in files:
                if name.endswith('.java'):
                    yield os.path.join(base, name)


def read(path):
    with open(path, encoding='utf-8') as handle:
        return handle.read()


def main():
    # 1. The common (client-safe) source set must not reference EventHelper at all.
    for path in java_files(COMMON, COMPAT):
        content = read(path)
        if 'com.gamerforea.eventhelper' in content:
            fail('EventHelper reference outside of the server flavor: ' + os.path.relpath(path, ROOT))

    # 2. The client flavor must not reference EventHelper either.
    for path in java_files(CLIENT):
        if 'com.gamerforea.eventhelper' in read(path):
            fail('EventHelper reference in the client flavor: ' + os.path.relpath(path, ROOT))

    # 3. The server flavor must actually provide both flavor entry points.
    bootstrap = os.path.join(SERVER, 'com', 'gamerforea', 'buildcraft', 'Bootstrap.java')
    provider = os.path.join(SERVER, 'com', 'gamerforea', 'buildcraft', 'EventHelperProtection.java')
    client_bootstrap = os.path.join(CLIENT, 'com', 'gamerforea', 'buildcraft', 'Bootstrap.java')
    for path in (bootstrap, provider, client_bootstrap):
        if not os.path.isfile(path):
            fail('Missing flavor class: ' + os.path.relpath(path, ROOT))

    # 4. Every patched class that performs world modifications must use the Protection facade.
    expected_hooks = {
        'buildcraft/core/lib/utils/BlockMiner.java': ['fake.cantBreak'],
        'buildcraft/core/builders/BuildingSlotBlock.java': ['Protection.cantBreak'],
        'buildcraft/core/blueprints/BptBuilderBase.java': ['fake.cantBreak', 'Protection.cantBreak'],
        'buildcraft/core/blueprints/BptBuilderBlueprint.java': ['fake.cantBreak', 'Protection.cantBreak'],
        'buildcraft/core/blueprints/BptBuilderTemplate.java': ['fake.cantBreak'],
        'buildcraft/factory/TilePump.java': ['isPumpDenied'],
        'buildcraft/factory/TileFloodGate.java': ['fake.cantBreak'],
        'buildcraft/factory/TileMiningWell.java': ['fake.cantBreak'],
        'buildcraft/transport/pipes/PipeItemsStripes.java': ['fake.cantBreak'],
        'buildcraft/robotics/ai/AIRobotBreak.java': ['fake.cantBreak'],
        'buildcraft/robotics/ai/AIRobotHarvest.java': ['fake.cantBreak'],
        'buildcraft/robotics/ai/AIRobotPumpBlock.java': ['fake.cantBreak'],
        'buildcraft/robotics/ai/AIRobotAttack.java': ['fake.cantDamage'],
        'buildcraft/robotics/ai/AIRobotUseToolOnBlock.java': ['fake.cantBreak', 'Protection.cantInteract'],
        'buildcraft/core/ItemWrench.java': ['Protection.cantBreak'],
        'buildcraft/api/blueprints/SchematicMask.java': ['Protection.cantBreak'],
    }
    for relative, needles in expected_hooks.items():
        path = os.path.join(COMMON, relative)
        if not os.path.isfile(path):
            fail('Missing patched class: ' + relative)
            continue
        content = read(path)
        for needle in needles:
            if needle not in content:
                fail('{} does not contain "{}" any more'.format(relative, needle))

    # 4b. The compile-only CoFH API jar is the one file in lib/ that is not downloaded.
    cofh = [name for name in os.listdir(os.path.join(ROOT, 'lib')) if name.startswith('CoFHAPI-')]
    if not cofh:
        fail('lib/CoFHAPI-*.jar is missing: BuildCraft 7.2.x no longer shades cofh.api')

    # 5. Owner plumbing must stay in place.
    owner_holders = [
        'buildcraft/core/lib/block/TileBuildCraft.java',
        'buildcraft/transport/TileGenericPipe.java',
        'buildcraft/api/robots/EntityRobotBase.java',
    ]
    for relative in owner_holders:
        path = os.path.join(COMMON, relative)
        content = read(path)
        if 'Protection.owner(this)' not in content:
            fail(relative + ' lost the fake player owner handle')
        if 'setOwner(' not in content and 'fake.writeToNBT' not in content:
            fail(relative + ' lost the owner persistence')

    # 6. Recipe changes of the fork must stay in place.
    builders = os.path.join(COMMON, 'buildcraft', 'BuildCraftBuilders.java')
    builders_content = read(builders)
    for line in builders_content.splitlines():
        stripped = line.strip()
        if 'addCraftingRecipe' in stripped and 'quarryBlock' in stripped and not stripped.startswith('//'):
            fail('The quarry recipe came back in BuildCraftBuilders.loadRecipes()')

    # 6b. The release jars must be reobfuscated (MCP -> SRG), otherwise the game crashes
    # with NoSuchMethodError on the first Minecraft call of a patched class.
    build_gradle = read(os.path.join(ROOT, 'build.gradle'))
    if 'ReobfuscatedJar' not in build_gradle or 'reobfJars' not in build_gradle:
        fail('build.gradle lost the reobfuscation of the release jars')

    # 7. Every version is expected to be described in CHANGELOG.md (the release body is
    # rendered from it by tools/render_release_notes.py).
    properties = read(os.path.join(ROOT, 'gradle.properties'))
    match = re.search(r'^modVersion=(.+)$', properties, re.M)
    if not match:
        fail('gradle.properties has no modVersion')
    else:
        version = match.group(1).strip()
        changelog = os.path.join(ROOT, 'CHANGELOG.md')
        if not os.path.isfile(changelog):
            fail('CHANGELOG.md is missing')
        elif not re.search(r'^##\s+' + re.escape(version) + r'\b', read(changelog), re.M):
            fail('CHANGELOG.md has no section for version ' + version)

    # 8. The patch marker bookkeeping should not shrink (guards against accidental reverts).
    markers = 0
    for path in java_files(COMMON):
        markers += read(path).count('TODO gamerforEA')
    if markers < 150:
        fail('Only {} gamerforEA markers left (expected at least 150) - a patch was probably reverted'.format(markers))

    if failures:
        print('Patch checks FAILED:')
        for message in failures:
            print('  - ' + message)
        return 1

    print('Patch checks passed ({} markers, {} common files)'.format(markers, len(list(java_files(COMMON)))))
    return 0


if __name__ == '__main__':
    sys.exit(main())
