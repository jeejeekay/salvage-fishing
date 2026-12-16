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
versions.json says which layers, loader and tool versions each Minecraft version uses.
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
    proj = os.path.join(out, loader)
    values = {
        'LOADER': loader, 'MC': version, 'JAVA': v['java'], 'CI_JAVA': v['ci_java'], 'MODDEV': v['moddev'],
        'MODSTOML': v.get('modstoml', 'mods.toml'), 'LOOT_DIR': v['loot_dir'],
        'LOADER_NAME': {'forge': 'Forge', 'neoforge': 'NeoForge'}[loader],
        'MOD_VERSION': cfg['mod']['mod_version'],
        # versions whose screenshot run has to be inside a world open the world named "demo" straight away
        'DEMO_ARGS': "\n            programArguments.addAll '--quickPlaySingleplayer', 'demo'" if v.get('demo') == 'world' else '',
    }

    # sources
    copy_tree(os.path.join(ROOT, 'common', 'java'), os.path.join(proj, 'src/main/java'))
    copy_tree(os.path.join(ROOT, 'common', 'resources'), os.path.join(proj, 'src/main/resources'))
    copy_tree(os.path.join(ROOT, 'test', 'common', 'java'), os.path.join(proj, 'src/selftest/java'))
    for layer in v['layers']:
        n = copy_tree(os.path.join(ROOT, 'layers', layer, 'java'), os.path.join(proj, 'src/main/java'))
        n += copy_tree(os.path.join(ROOT, 'layers', layer, 'resources'), os.path.join(proj, 'src/main/resources'))
        n += copy_tree(os.path.join(ROOT, 'test', layer, 'java'), os.path.join(proj, 'src/selftest/java'))
        if n == 0:
            sys.exit('layer %s has no files' % layer)
    for path in v.get('remove', []):
        os.remove(os.path.join(proj, path))
    # names Minecraft changed without changing what they do (e.g. ResourceLocation became Identifier in 1.21.11)
    for old, new in v.get('replace', []):
        for base, _, files in os.walk(os.path.join(proj, 'src')):
            for f in files:
                if f.endswith('.java'):
                    path = os.path.join(base, f)
                    text = open(path).read()
                    if old in text:
                        write(path, text.replace(old, new))

    # Gradle
    write(os.path.join(proj, 'build.gradle'), fill(open(os.path.join(ROOT, 'build', v['build'], 'build.gradle')).read(), values))
    write(os.path.join(proj, 'settings.gradle'), fill(open(os.path.join(ROOT, 'build/shared/settings.gradle')).read(), values))
    write(os.path.join(proj, '.gitignore'), open(os.path.join(ROOT, 'build/shared/gitignore')).read())
    props = ['org.gradle.jvmargs=-Xmx2G', 'org.gradle.daemon=true', 'org.gradle.parallel=true', 'org.gradle.caching=true', '']
    props += ['%s=%s' % kv for kv in v['props'].items()]
    props += ['', '# The same on every Minecraft branch (set in versions.json on the "source" branch)']
    props += ['%s=%s' % kv for kv in cfg['mod'].items()]
    write(os.path.join(proj, 'gradle.properties'), '\n'.join(props) + '\n')
    copy_tree(os.path.join(ROOT, 'wrapper', v['gradle']), proj)
    os.chmod(os.path.join(proj, 'gradlew'), 0o755)

    # GitHub workflow, readme, licence
    write(os.path.join(out, '.github/workflows/build.yml'), fill(open(os.path.join(ROOT, 'ci/build.yml')).read(), values))
    for f in os.listdir(os.path.join(ROOT, 'ci/scripts')):
        write(os.path.join(out, '.github/scripts', f), open(os.path.join(ROOT, 'ci/scripts', f)).read(), True)
    write(os.path.join(out, 'README.md'), fill(open(os.path.join(ROOT, 'docs/README.branch.md')).read(), values))
    write(os.path.join(out, 'README-BUILD.md'), fill(open(os.path.join(ROOT, 'docs/README-BUILD.branch.md')).read(), values))
    shutil.copyfile(os.path.join(ROOT, 'LICENSE'), os.path.join(out, 'LICENSE'))
    write(os.path.join(out, '.gitattributes'), '* text=auto eol=lf\n*.bat text eol=crlf\n*.png binary\n*.jar binary\n')
    if v.get('demo') == 'world':
        write(os.path.join(out, '.ci/demo-world'), 'The screenshot run opens a test world first (items only exist inside a world on this version).\n')
    if probe:
        write(os.path.join(out, '.ci/probe.txt'), open(probe).read())
    print('generated', version, '->', out)


if __name__ == '__main__':
    main()
