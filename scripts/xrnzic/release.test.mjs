// Runs release.mjs whole against made-up git, gh and Android tools: what reaches a release, and what
// stops before the key is used.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';

const here = import.meta.dirname;
const SIGNER = fs.readFileSync(path.join(here, 'release.mjs'), 'utf8').match(/'([0-9a-f]{64})'/)?.[1];

function release({ permissions = ['android.permission.INTERNET'], signer = SIGNER, event = 'push' } = {}) {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'release-test-'));
  try {
    const put = (file, text, mode) => {
      fs.mkdirSync(path.dirname(path.join(dir, file)), { recursive: true });
      fs.writeFileSync(path.join(dir, file), text, { mode });
    };
    const program = (file, body) => put(file, `#!/bin/sh\necho "$(basename "$0") $*" >> "${dir}/calls"\n${body}\n`, 0o755);
    for (const f of ['release.mjs', 'permissions.mjs']) {
      if (fs.existsSync(path.join(here, f))) put(`repo/scripts/xrnzic/${f}`, fs.readFileSync(path.join(here, f)));
    }
    put('xrn-signing.properties', 'storeFile=none.jks\nstorePassword=a\nkeyAlias=b\nkeyPassword=c\n');
    program('bin/git', `case "$*" in rev-parse*) echo 0123456789abcdef;; *xrnzic.properties) echo version=9.9.9;; *libs.versions.toml) echo 'version-name = "1.2.3"';; esac`);
    // GitHub has one passing build of the commit, started by `event`.
    program('bin/gh', `case "$*" in
      "run list"*"--event push"*) [ ${event} != push ] || echo 77;;
      "run list"*) echo 77;;
      "run download"*) for a in "$@"; do to="$a"; done; for abi in arm64-v8a universal; do echo apk > "$to/androidApp-$abi-release-unsigned.apk"; done;;
    esac`);
    const tools = 'sdk/build-tools/1.0.0';
    program(`${tools}/aapt2`, `case "$2" in
      permissions) printf "%s\\n" ${permissions.map((p) => `"uses-permission: name='${p}'"`).join(' ')};;
      badging) echo "package: name='com.xern.xrnzic' versionCode='1' versionName='9.9.9'";;
    esac`);
    program(`${tools}/apksigner`, `[ "$1" = verify ] && echo "Signer #1 certificate SHA-256 digest: ${signer}" || :`);
    program(`${tools}/zipalign`, ':');
    fs.mkdirSync(path.join(dir, 'tmp'));
    const ran = spawnSync(process.execPath, [path.join(dir, 'repo/scripts/xrnzic/release.mjs')], {
      encoding: 'utf8',
      env: { PATH: `${dir}/bin:${process.env.PATH}`, HOME: dir, TMPDIR: path.join(dir, 'tmp'), ANDROID_HOME: path.join(dir, 'sdk') },
    });
    const calls = fs.readFileSync(path.join(dir, 'calls'), 'utf8').split('\n');
    return {
      status: ran.status,
      said: ran.stdout + ran.stderr,
      signed: calls.filter((c) => c.startsWith('apksigner sign')).length,
      published: calls.filter((c) => c.startsWith('gh release create')),
      left: fs.readdirSync(path.join(dir, 'tmp')),
    };
  } finally {
    fs.rmSync(dir, { recursive: true });
  }
}

test('a build like the last one is signed and published', () => {
  const r = release();
  assert.equal(r.status, 0, r.said);
  assert.equal(r.signed, 2);
  assert.match(r.published[0], /xrnzic-v9\.9\.9 \S+arm64-v8a\.apk \S+universal\.apk .*--target 0123456789abcdef/);
  assert.deepEqual(r.left, []);
});

test('one that asks for a new permission is never signed, and leaves nothing behind', () => {
  const r = release({ permissions: ['android.permission.INTERNET', 'android.permission.READ_CONTACTS'] });
  assert.equal(r.status, 1);
  assert.match(r.said, /asks for android\.permission\.READ_CONTACTS/);
  assert.equal(r.signed, 0);
  assert.deepEqual(r.published, []);
  assert.deepEqual(r.left, []);
});

test('one signed with another key is not published', () => {
  const r = release({ signer: 'f'.repeat(64) });
  assert.equal(r.status, 1);
  assert.deepEqual(r.published, []);
  assert.deepEqual(r.left, []);
});

test("a pull request's build of the same commit is not what is released", () => {
  const r = release({ event: 'pull_request' });
  assert.equal(r.status, 1);
  assert.match(r.said, /no finished, passing build/);
  assert.deepEqual(r.published, []);
});
