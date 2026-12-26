// Publishes xrnzic's current version: takes the APKs GitHub built from exactly this commit, signs
// them with the key on this computer, and makes the release every installed copy is offered.
//   node scripts/xrnzic/release.mjs [--dry-run]
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

const REPO = 'Xernnn/xrnzic-android';
const ID = 'com.xern.xrnzic';
const dry = process.argv.includes('--dry-run');
const root = path.join(import.meta.dirname, '../..');
process.chdir(root);
const run = (cmd, ...args) => execFileSync(cmd, args, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'inherit'] }).trim();
const die = (why) => { console.error(why); process.exit(1); };
const props = (text) => Object.fromEntries(text.split('\n').filter((l) => /^\w+=/.test(l)).map((l) => [l.slice(0, l.indexOf('=')), l.slice(l.indexOf('=') + 1).trim()]));

const keys = path.join(root, '../xrn-signing.properties');
if (!fs.existsSync(keys)) die('Run this from the main checkout: the signing key is beside it.');
const key = props(fs.readFileSync(keys, 'utf8'));
const tools = path.join(process.env.ANDROID_HOME ?? path.join(os.homedir(), 'Android/Sdk'), 'build-tools');
const newest = fs.readdirSync(tools).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).at(-1);
const tool = (name) => path.join(tools, newest, name);

run('git', 'fetch', '--quiet', 'origin', 'xrnzic');
const sha = run('git', 'rev-parse', 'origin/xrnzic');
const { version } = props(run('git', 'show', `${sha}:xrnzic.properties`));
const limusic = run('git', 'show', `${sha}:gradle/libs.versions.toml`).match(/^version-name *= *"(.+)"/m)[1];
const tag = `xrnzic-v${version}`;
if (run('gh', 'release', 'list', '--repo', REPO, '--limit', '200', '--json', 'tagName', '--jq', '.[].tagName').split('\n').includes(tag))
  die(`${tag} is already released. Raise the version in xrnzic.properties first.`);

const id = run('gh', 'run', 'list', '--repo', REPO, '--workflow', 'xrnzic.yml', '--branch', 'xrnzic', '--commit', sha,
  '--status', 'success', '--limit', '1', '--json', 'databaseId', '--jq', '.[0].databaseId // ""');
if (!id) die(`GitHub has no finished, passing build of ${sha.slice(0, 8)} yet: gh run list --repo ${REPO}`);

const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'xrnzic-release-'));
try {
  run('gh', 'run', 'download', id, '--repo', REPO, '--name', 'xrnzic-apk', '--dir', dir);
  const files = ['arm64-v8a', 'universal'].map((abi) => {
    const from = path.join(dir, `androidApp-${abi}-release-unsigned.apk`);
    const to = path.join(dir, `xrnzic-${version}-${abi}.apk`);
    // The passwords go through the environment: an argument shows in the process list.
    execFileSync(tool('apksigner'), ['sign', '--ks', path.join(root, '..', key.storeFile), '--ks-key-alias', key.keyAlias,
      '--ks-pass', 'env:XRN_STORE', '--key-pass', 'env:XRN_KEY', '--out', to, from],
    { stdio: 'inherit', env: { ...process.env, XRN_STORE: key.storePassword, XRN_KEY: key.keyPassword } });
    run(tool('zipalign'), '-c', '-P', '16', '4', to);
    const about = run(tool('aapt2'), 'dump', 'badging', to).split('\n')[0];
    if (!about.includes(`name='${ID}'`) || !about.includes(`versionName='${version}'`)) die(`Wrong app in ${to}: ${about}`);
    return to;
  });
  const cert = run(tool('apksigner'), 'verify', '--print-certs', files[0]).match(/SHA-256 digest: (\w+)/)[1];
  console.log(`xrnzic ${version} on Limusic ${limusic}, commit ${sha.slice(0, 8)}, build ${id}\nSigned by ${cert}`);
  if (dry) console.log('Dry run: signed, nothing published.');
  else console.log(run('gh', 'release', 'create', tag, ...files, '--repo', REPO, '--target', sha, '--latest',
    '--title', `xrnzic ${version}`, '--notes', `Built on Limusic ${limusic}.`));
} finally {
  fs.rmSync(dir, { recursive: true });
}
