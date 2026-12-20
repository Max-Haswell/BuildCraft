#!/usr/bin/env python3
"""
Re-applies our patch onto a newer upstream BuildCraft source tree.

The patched classes in src/main/java are copies of upstream BuildCraft classes with small
local hooks ("// TODO gamerforEA code start" blocks and friends). Upstream reformatted every
file (allman braces here, 4-space K&R there), so a plain diff/merge is useless: this script
compares *normalized* lines (dropped indentation, brace style collapsed, `this.` removed) and
then replays the differences onto the upstream file, keeping upstream's own formatting.

    python3 tools/port_patch.py --base /tmp/bc123 --upstream /tmp/bc722/src/main/java \
        --out /tmp/ported --report /tmp/port-report.txt

The result is meant to be reviewed: the report lists every hunk that could not be placed
automatically (upstream reworked that region), and tools/check_patches.py still has to find
all markers in the ported tree.
"""
import argparse
import difflib
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OURS = os.path.join(ROOT, 'src', 'main', 'java')
INDENT_UNIT = '    '


class SourceFile:
    """Java file split into normalized lines with the real line index behind each one."""

    def __init__(self, path):
        with open(path, encoding='utf-8', errors='replace') as handle:
            self.lines = handle.read().splitlines()
        self.norm = []
        self.map = []
        for index, raw in enumerate(self.lines):
            text = re.sub(r'\s+', ' ', raw.strip())
            text = re.sub(r'\bthis\.', '', text)
            if not text:
                continue
            if text == '{':
                if self.norm:
                    self.norm[-1] += ' {'
                continue
            if text.startswith('}') and self.norm:
                self.norm[-1] += ' ' + text
                continue
            if re.match(r'^(else\b|\} else\b|catch\b|\} catch\b|finally\b|\} finally\b)', text) and self.norm:
                self.norm[-1] += ' ' + text
                continue
            self.norm.append(text)
            self.map.append(index)

    def real(self, index):
        return self.lines[self.map[index]]

    def indent_of(self, index):
        line = self.real(index)
        expanded = line.expandtabs(4)
        return len(expanded) - len(expanded.lstrip(' '))


def level(indent):
    return indent // 4


def find_all(target, needle):
    hits = []
    if not needle:
        return hits
    for start in range(len(target) - len(needle) + 1):
        if target[start:start + len(needle)] == needle:
            hits.append(start)
    return hits


def locate(target, before, changed, after):
    """Finds the region of `target` that corresponds to `changed`.

    Returns (start, length) in target's normalized lines, or None. Tries the exact block
    first, then the same block between its surrounding context - which covers upstream
    edits inside the block itself (our deleted quarry recipe, reworked methods, ...).
    """
    attempts = [
        (before + changed + after, len(before)),
        (before + changed, len(before)),
        (changed + after, 0),
        (changed, 0),
    ]
    for needles, offset in attempts:
        if not any(needles):
            continue
        hits = find_all(target, needles)
        if len(hits) == 1:
            return hits[0] + offset, len(changed)
        if hits and len(changed) > 2:
            return hits[0] + offset, len(changed)

    # between the anchors: replace whatever upstream has between them
    head = before[-3:]
    tail = after[:3]
    head_hits = find_all(target, head) if head else []
    if len(head_hits) == 1 and tail:
        start = head_hits[0] + len(head)
        tail_hits = [hit for hit in find_all(target[start:], tail)]
        if len(tail_hits) == 1:
            length = tail_hits[0]
            if length <= 3 * len(changed) + 24:
                return start, length
    if len(head_hits) == 1 and not tail:
        start = head_hits[0] + len(head)
        hits = find_all(target[start:], changed)
        if len(hits) == 1 and hits[0] <= 3 * len(changed) + 24:
            return start + hits[0], len(changed)
    return None


def reindent(text, delta):
    if delta == 0:
        return text
    expanded = text.expandtabs(4)
    current = len(expanded) - len(expanded.lstrip(' '))
    new_indent = max(0, current + delta)
    return ' ' * new_indent + expanded.lstrip(' ')


def port_file(rel, base_dir, upstream_dir, ours_dir, log):
    base = SourceFile(os.path.join(base_dir, rel))
    ours = SourceFile(os.path.join(ours_dir, rel))
    target = SourceFile(os.path.join(upstream_dir, rel))

    sm = difflib.SequenceMatcher(None, base.norm, ours.norm, autojunk=False)
    edits = []
    failed = 0

    for tag, i1, i2, j1, j2 in sm.get_opcodes():
        if tag == 'equal':
            continue
        before = base.norm[max(i1 - 3, 0):i1]
        changed = base.norm[i1:i2]
        after = base.norm[i2:i2 + 3]

        hit = locate(target.norm, before, changed, after)
        if hit is None:
            failed += 1
            log.append('MISS {}\n  base lines {}-{}: {}'.format(
                rel, i1 + 1, i2,
                ' / '.join(line[:110] for line in (changed or ours.norm[j1:j2])[:4])))
            continue

        start, length = hit
        if length:
            real_start = target.map[start]
            real_end = target.map[start + length - 1]
            anchor_indent = target.indent_of(start)
        else:
            real_start = real_end = target.map[start - 1] if start else -1
            anchor_indent = target.indent_of(start - 1) if start else 0

        base_indent = base.indent_of(i1) if i1 < len(base.norm) else anchor_indent
        delta = anchor_indent - base_indent
        replacement = [reindent(ours.real(k), delta) for k in range(j1, j2)]

        if length:  # replace the matched upstream block
            edits.append((real_start, real_end + 1, replacement))
        elif real_start >= 0:  # pure insertion right after the anchor line
            edits.append((real_start + 1, real_start + 1, replacement))
        else:  # file starts with an insertion
            edits.append((0, 0, replacement))

    lines = list(target.lines)
    for start, end, replacement in sorted(edits, key=lambda e: -e[0]):
        lines[start:end] = replacement
    return lines, failed


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base', required=True, help='sources of the version our patch is based on')
    parser.add_argument('--upstream', required=True, help='src/main/java of the newer upstream')
    parser.add_argument('--ours', default=OURS)
    parser.add_argument('--out', required=True, help='where the ported tree is written')
    parser.add_argument('--report', default=None)
    parser.add_argument('--only', default=None, help='comma separated paths to port')
    args = parser.parse_args()

    only = {p.strip() for p in args.only.split(',')} if args.only else None
    files = []
    for root, _, names in os.walk(args.ours):
        for name in names:
            if not name.endswith('.java'):
                continue
            rel = os.path.relpath(os.path.join(root, name), args.ours)
            if rel.startswith('com/gamerforea'):
                continue
            if only and rel not in only:
                continue
            files.append(rel)

    log = []
    total_failed = 0
    problems = []
    for rel in sorted(files):
        upstream_path = os.path.join(args.upstream, rel)
        if not os.path.isfile(upstream_path):
            problems.append('missing upstream file: ' + rel)
            continue
        lines, failed = port_file(rel, args.base, args.upstream, args.ours, log)
        total_failed += failed
        out_path = os.path.join(args.out, rel)
        os.makedirs(os.path.dirname(out_path), exist_ok=True)
        with open(out_path, 'w', encoding='utf-8') as handle:
            handle.write('\n'.join(lines) + '\n')

    text = 'ported {} files, {} hunks left for manual review\n\n'.format(len(files), total_failed)
    text += '\n'.join(log)
    if problems:
        text += '\n\n' + '\n'.join(problems)
    if args.report:
        with open(args.report, 'w', encoding='utf-8') as handle:
            handle.write(text)
    print(text[:4000])
    return 0


if __name__ == '__main__':
    sys.exit(main())
