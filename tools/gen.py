#!/usr/bin/env python3
"""
Builds the files of one Minecraft branch (mc/<version>) from this branch.

    python3 tools/gen.py <version> <output folder> [--probe <file>]

A branch is put together from:
    common/java, common/resources        the mod itself, the same on every version
    layers/<layer>/java|resources        the small per-version parts, in the order "layers" lists them
                                         (a later layer's file replaces an earlier one's with the same path)
    test/common, test/<layer>            the build-only checks (src/selftest)
    build/, wrapper/, ci/                Gradle files, the Gradle wrapper, the GitHub workflow
versions.json says which layers, loader and tool versions each Minecraft version uses. A version with a "fabric"
block also gets a second project, fabric/, beside its forge/ or neoforge/ one: the same layers for everything
that is plain Minecraft, then the fabric-* layers, which replace every loader-specific class.
"""
import json, os, shutil, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))


def copy_tree(src, dst):
    if not os.path.isdir(src):
        return 0
    n = 0
    for base, _, files in os.walk(src):
        for f in files:
            rel = os.path.relpath(os.path.join(base, f), src)
            out = os.path.join(dst, rel)
            os.makedirs(os.path.dirname(out), exist_ok=True)
            shutil.copyfile(os.path.join(base, f), out)
            n += 1
    return n


def fill(text, values):
    for k, v in values.items():
        text = text.replace('@' + k + '@', str(v))
    return text


def write(path, text, executable=False):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', newline='\n') as f:
        f.write(text)
    if executable:
        os.chmod(path, 0o755)


def project(cfg, version, v, loader, spec, out):
    """One Gradle project (one loader) of a Minecraft branch, in <out>/<loader>/."""
    proj = os.path.join(out, loader)
    values = {
        'LOADER': loader, 'MC': version, 'JAVA': spec['java'], 'CI_JAVA': spec['ci_java'], 'MODDEV': spec.get('moddev', ''),
        'MODSTOML': spec.get('modstoml', 'mods.toml'), 'LOOT_DIR': v['loot_dir'],
        'LOADER_NAME': {'forge': 'Forge', 'neoforge': 'NeoForge', 'fabric': 'Fabric'}[loader],
        'MOD_VERSION': cfg['mod']['mod_version'],
        # versions whose screenshot run has to be inside a world open the world named "demo" straight away
        'DEMO_ARGS': "\n            programArguments.addAll '--quickPlaySingleplayer', 'demo'" if v.get('demo') == 'world' else '',
        'FABRIC_DEMO_ARGS': "\n            programArgs '--quickPlaySingleplayer', 'demo'\n            property 'salvagefishing.demo.world', 'true'" if v.get('demo') == 'world' else '',
        # Fabric from 26.1: the game is not obfuscated, so Loom has nothing to remap
        # the plugin's id: 'fabric-loom' up to Loom 1.13, 'net.fabricmc.fabric-loom-remap' from 1.14 for an obfuscated
        # Minecraft, 'net.fabricmc.fabric-loom' for 26.1+ (set per version as "loom_plugin" when it isn't the default)
        'LOOM_PLUGIN': spec.get('loom_plugin') or ('net.fabricmc.fabric-loom' if spec.get('unobfuscated') else 'net.fabricmc.fabric-loom-remap'),
        'LOOM_MAPPINGS': '' if spec.get('unobfuscated') else '\n    mappings loom.officialMojangMappings()',
        'LOOM_MOD': 'implementation' if spec.get('unobfuscated') else 'modImplementation',
    }

    # sources
    copy_tree(os.path.join(ROOT, 'common', 'java'), os.path.join(proj, 'src/main/java'))
    copy_tree(os.path.join(ROOT, 'common', 'resources'), os.path.join(proj, 'src/main/resources'))
    copy_tree(os.path.join(ROOT, 'test', 'common', 'java'), os.path.join(proj, 'src/selftest/java'))
    for layer in spec['layers']:
        n = copy_tree(os.path.join(ROOT, 'layers', layer, 'java'), os.path.join(proj, 'src/main/java'))
        n += copy_tree(os.path.join(ROOT, 'layers', layer, 'resources'), os.path.join(proj, 'src/main/resources'))
        n += copy_tree(os.path.join(ROOT, 'test', layer, 'java'), os.path.join(proj, 'src/selftest/java'))
        n += copy_tree(os.path.join(ROOT, 'test', layer, 'resources'), os.path.join(proj, 'src/selftest/resources'))
        if n == 0:
            sys.exit('layer %s has no files' % layer)
    for path in spec.get('remove', []):
        full = os.path.join(proj, path)
        if os.path.exists(full):
            os.remove(full)
    # names Minecraft (or the loader's API) changed without changing what they do (e.g. ResourceLocation became
    # Identifier in 1.21.11)
    for old, new in spec.get('replace', []):
        for base, _, files in os.walk(os.path.join(proj, 'src')):
            for f in files:
                if f.endswith('.java'):
                    path = os.path.join(base, f)
                    text = open(path).read()
                    if old in text:
                        write(path, text.replace(old, new))

    # Gradle
    write(os.path.join(proj, 'build.gradle'), fill(open(os.path.join(ROOT, 'build', spec['build'], 'build.gradle')).read(), values))
    settings = 'build/fabric/settings.gradle' if loader == 'fabric' else 'build/shared/settings.gradle'
    write(os.path.join(proj, 'settings.gradle'), fill(open(os.path.join(ROOT, settings)).read(), values))
    write(os.path.join(proj, '.gitignore'), open(os.path.join(ROOT, 'build/shared/gitignore')).read())
    props = ['org.gradle.jvmargs=-Xmx2G', 'org.gradle.daemon=true', 'org.gradle.parallel=true', 'org.gradle.caching=true', '']
    props += ['%s=%s' % kv for kv in spec['props'].items()]
    props += ['', '# The same on every Minecraft branch (set in versions.json on the "source" branch)']
    props += ['%s=%s' % kv for kv in cfg['mod'].items()]
    write(os.path.join(proj, 'gradle.properties'), '\n'.join(props) + '\n')
    copy_tree(os.path.join(ROOT, 'wrapper', spec['gradle']), proj)
    os.chmod(os.path.join(proj, 'gradlew'), 0o755)
    return values


def fabric_spec(v):
    """The Fabric project of a version: its own settings, on top of what the version says for every loader."""
    f = dict(v['fabric'])
    f.setdefault('build', 'fabric')
    f.setdefault('java', v['java'])
    f.setdefault('ci_java', v['java'])
    f['replace'] = v.get('replace', []) + f.get('replace', [])
    return f


def main():
    args = sys.argv[1:]
    probe = None
    if '--probe' in args:
        i = args.index('--probe')
        probe = args[i + 1]
        del args[i:i + 2]
    version, out = args
    cfg = json.load(open(os.path.join(ROOT, 'versions.json')))
    v = cfg['versions'][version]
    loader = v['loader']
    if os.path.exists(out):
        shutil.rmtree(out)
    values = project(cfg, version, v, loader, v, out)
    loaders = [(loader, v['ci_java'])]
    if 'fabric' in v:
        spec = fabric_spec(v)
        project(cfg, version, v, 'fabric', spec, out)
        loaders.append(('fabric', spec['ci_java']))
    # the workflow builds every loader's project: one job each
    values['CI_MATRIX'] = '\n'.join('          - { loader: %s, java: "%s" }' % l for l in loaders)
    values['LOADERS'] = ' and '.join('`%s/`' % l[0] for l in loaders)
    values['FABRIC_NOTE'] = ('\n- `fabric/` is the same mod for Fabric (`gradlew build` there makes `fabric/build/libs/salvagefishing-fabric-mc%s-<version>.jar`). '
                             'It has the same `src/main` and `src/selftest` layout; only the loader-specific classes differ.' % v['fabric']['props']['mc_label']) if 'fabric' in v else ''

    # GitHub workflow, readme, licence
    write(os.path.join(out, '.github/workflows/build.yml'), fill(open(os.path.join(ROOT, 'ci/build.yml')).read(), values))
    for f in os.listdir(os.path.join(ROOT, 'ci/scripts')):
        write(os.path.join(out, '.github/scripts', f), open(os.path.join(ROOT, 'ci/scripts', f)).read(), True)
    write(os.path.join(out, 'README.md'), fill(open(os.path.join(ROOT, 'docs/README.branch.md')).read(), values))
    write(os.path.join(out, 'README-BUILD.md'), fill(open(os.path.join(ROOT, 'docs/README-BUILD.branch.md')).read(), values))
    shutil.copyfile(os.path.join(ROOT, 'LICENSE'), os.path.join(out, 'LICENSE'))
    shutil.copyfile(os.path.join(ROOT, 'CHANGELOG.md'), os.path.join(out, 'CHANGELOG.md'))
    write(os.path.join(out, '.gitattributes'), '* text=auto eol=lf\n*.bat text eol=crlf\n*.png binary\n*.jar binary\n')
    if v.get('demo') == 'world':
        write(os.path.join(out, '.ci/demo-world'), 'The screenshot run opens a test world first (items only exist inside a world on this version).\n')
    if probe:
        write(os.path.join(out, '.ci/probe.txt'), open(probe).read())
    print('generated', version, '->', out)


if __name__ == '__main__':
    main()
