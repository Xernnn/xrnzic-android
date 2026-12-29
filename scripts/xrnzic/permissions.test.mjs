import assert from 'node:assert/strict';
import fs from 'node:fs';
import test from 'node:test';
import { ALLOWED, asked, beyond } from './permissions.mjs';

const dump = `package: com.xern.xrnzic
uses-permission: name='android.permission.INTERNET'
uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE' maxSdkVersion='28'
permission: com.xern.xrnzic.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION
uses-permission: name='com.xern.xrnzic.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'
`;

test('the permissions xrnzic already asks for go through', () => {
  assert.deepEqual(asked(dump), ['android.permission.INTERNET', 'android.permission.WRITE_EXTERNAL_STORAGE up to 28',
    'com.xern.xrnzic.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION']);
  assert.deepEqual(beyond(dump), []);
});

test('a new one is named, however it is asked for', () => {
  assert.deepEqual(beyond(`${dump}uses-permission: name='android.permission.READ_CONTACTS'\n`), ['android.permission.READ_CONTACTS']);
  assert.deepEqual(beyond(`${dump}uses-permission-sdk-23: name='android.permission.READ_SMS'\n`), ['android.permission.READ_SMS']);
  // An old one that loses its limit is a new one.
  assert.deepEqual(beyond(`${dump}uses-permission: name='android.permission.WRITE_EXTERNAL_STORAGE'\n`), ['android.permission.WRITE_EXTERNAL_STORAGE']);
});

test('an answer that cannot be read is not a pass', () => {
  assert.throws(() => beyond(''));
  assert.throws(() => beyond("uses-permission: 'android.permission.INTERNET'"));
});

test('every permission in the manifest is on the list', () => {
  const manifest = fs.readFileSync(new URL('../../androidApp/src/main/AndroidManifest.xml', import.meta.url), 'utf8');
  const names = [...manifest.matchAll(/<uses-permission[^>]*?android:name="([^"]+)"/gs)].map((m) => m[1]);
  assert.ok(names.includes('android.permission.RECORD_AUDIO'));
  const allowed = new Set([...ALLOWED].map((p) => p.replace(/ up to \d+$/, '')));
  assert.deepEqual(names.filter((n) => !allowed.has(n)), []);
});
