#!/usr/bin/env python3
"""
Writes the list of jars of a release, from versions.json:

    python3 tools/release_manifest.py            ->  release/manifest.json and release/UPLOAD-LIST.md

One entry per jar: its file name, loader, the Minecraft versions it is for, the Java it needs, what it depends
on, and the branch it is built from. This is what an upload (by hand, or by a script) needs to know about each
file; nothing here uploads anything.
"""
import json, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LOADER_NAME = {'forge': 'Forge', 'neoforge': 'NeoForge', 'fabric': 'Fabric'}


def main():
    cfg = json.load(open(os.path.join(ROOT, 'versions.json')))
    mod = cfg['mod']
    jars = []
    for version, v in cfg['versions'].items():
        if 'game_versions' not in v:
            continue    # a version that is not released yet (no Fabric block, no game versions)
        specs = [(v['loader'], v, v['game_versions'], v['java'])]
        if 'fabric' in v:
            specs.append(('fabric', v['fabric'], v['fabric']['game_versions'], v['java']))
        for loader, spec, games, java in specs:
            jars.append({
                'file': '%s-%s-mc%s-%s.jar' % (mod['mod_id'], loader, spec['props']['mc_label'], mod['mod_version']),
                'loader': loader,
                'game_versions': games,
                'java': java,
                'requires': ['fabric-api'] if loader == 'fabric' else [],
                'branch': 'mc/' + version,
                'project': loader + '/',
            })
    manifest = {
        'mod_id': mod['mod_id'], 'name': mod['mod_name'], 'version': mod['mod_version'], 'license': mod['mod_license'],
        'release_type': 'release', 'client': 'required', 'server': 'required',
        'changelog': 'CHANGELOG.md', 'jars': jars,
    }
    os.makedirs(os.path.join(ROOT, 'release'), exist_ok=True)
    with open(os.path.join(ROOT, 'release', 'manifest.json'), 'w', newline='\n') as f:
        json.dump(manifest, f, indent=2)
        f.write('\n')
    lines = ['# %s %s: the files of this release' % (mod['mod_name'], mod['mod_version']), '',
             '%d jars. Each is one upload: pick the loader and tick the Minecraft versions in its row.' % len(jars),
             'Needed on both the client and the server. The Fabric jars need Fabric API; the others need nothing else.',
             'Release notes: `CHANGELOG.md`. (This list is written by `tools/release_manifest.py`; the same data is in `manifest.json`.)', '',
             '| File | Loader | Minecraft versions | Java | Needs |', '|---|---|---|---|---|']
    for j in jars:
        lines.append('| `%s` | %s | %s | %d | %s |' % (j['file'], LOADER_NAME[j['loader']], ', '.join(j['game_versions']), j['java'],
                                                       'Fabric API' if j['requires'] else '-'))
    with open(os.path.join(ROOT, 'release', 'UPLOAD-LIST.md'), 'w', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')
    print('%d jars -> release/manifest.json, release/UPLOAD-LIST.md' % len(jars))


if __name__ == '__main__':
    main()
