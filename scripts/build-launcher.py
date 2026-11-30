#!/usr/bin/env python3
"""Build the installable launcher with a persistent external signing key.

No private key, password, or credential is printed or placed in artifacts.
Build requires SHELBY_SIGNING_DIRECTORY (default sibling shelby-signing).
"""
import os
import subprocess
from pathlib import Path

root = Path(__file__).resolve().parents[1]
signing = Path(os.environ.get('SHELBY_SIGNING_DIRECTORY', str(root.parent / 'shelby-signing')))
key = signing / 'launcher.jks'
password = signing / 'launcher-password.txt'
if not key.is_file() or not password.is_file():
    raise SystemExit('Persistent signing material is missing. Restore the saved key; do not generate a replacement for an installed release.')
env = os.environ.copy()
env['SHELBY_LAUNCHER_KEYSTORE'] = str(key)
env['SHELBY_LAUNCHER_KEYSTORE_PASSWORD'] = password.read_text().strip()
env['SHELBY_LAUNCHER_KEY_PASSWORD'] = env['SHELBY_LAUNCHER_KEYSTORE_PASSWORD']
env['SHELBY_LAUNCHER_KEY_ALIAS'] = 'shelby-launcher'
subprocess.run(['bash', './gradlew', '--no-daemon', '--console=plain', ':launcher:testReleaseUnitTest', ':launcher:assembleRelease', ':launcher:lintRelease'], cwd=root, env=env, check=True)
