#!/usr/bin/env python3
"""Build an aligned, unsigned FitLog APK using a preinstalled SDK."""
import os
from pathlib import Path
import subprocess
import tempfile
import zipfile

ROOT = Path(__file__).resolve().parent


def main():
    sdk = os.getenv('ANDROID_HOME') or os.getenv('ANDROID_SDK_ROOT')
    if not sdk:
        raise SystemExit('Set ANDROID_HOME to the Android SDK directory')
    sdk = Path(sdk).resolve()
    platform = sdk / 'platforms/android-34/android.jar'
    tools = sdk / 'build-tools/34.0.0'
    if not platform.is_file() or not tools.is_dir():
        raise SystemExit('Install platforms;android-34 and build-tools;34.0.0')
    project = ROOT / 'project'
    output = ROOT / 'build'
    output.mkdir(exist_ok=True)
    env = os.environ.copy()
    if env.get('JAVA_HOME'):
        env['PATH'] = str(Path(env['JAVA_HOME']) / 'bin') + os.pathsep + env.get('PATH', '')

    def run(*args):
        subprocess.run([str(a) for a in args], check=True, cwd=ROOT, env=env)

    with tempfile.TemporaryDirectory(dir=output) as tmp:
        b = Path(tmp)
        for d in ('gen', 'classes', 'dex'):
            (b / d).mkdir()
        run(tools / 'aapt2', 'compile', '--dir', project / 'res', '-o', b / 'res.zip')
        run(tools / 'aapt2', 'link', '-o', b / 'base.apk', '-I', platform,
            '--manifest', project / 'AndroidManifest.xml', '-A', project / 'assets',
            '--java', b / 'gen', '--min-sdk-version', '29', '--target-sdk-version', '34', b / 'res.zip')
        run('javac', '-encoding', 'UTF-8', '--release', '8', '-cp', platform,
            '-d', b / 'classes', *sorted((b / 'gen').rglob('*.java')),
            *sorted((project / 'java').rglob('*.java')))
        run('jar', 'cf', b / 'classes.jar', '-C', b / 'classes', '.')
        run(tools / 'd8', '--release', '--min-api', '29', '--lib', platform,
            '--output', b / 'dex', b / 'classes.jar')
        with zipfile.ZipFile(b / 'base.apk', 'a', zipfile.ZIP_DEFLATED) as apk:
            for dex in sorted((b / 'dex').glob('classes*.dex')):
                apk.write(dex, dex.name)
        run(tools / 'zipalign', '-f', '4', b / 'base.apk', b / 'aligned.apk')
        run(tools / 'zipalign', '-c', '4', b / 'aligned.apk')
        target = output / 'FitLog-unsigned.apk'
        (b / 'aligned.apk').replace(target)
    print(target)


if __name__ == '__main__':
    main()
