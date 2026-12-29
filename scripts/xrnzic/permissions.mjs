// What xrnzic's APK may ask Android for: the list of 0.4.0's merged manifest. Limusic and its libraries
// can add to it with any release, and an update that is already installed gets most permissions without
// a question, so one that isn't here stops the build and the release. One added on purpose goes in here.
//   node scripts/xrnzic/permissions.mjs <apk>...
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';

export const ALLOWED = new Set([
  'android.permission.INTERNET',
  'android.permission.ACCESS_NETWORK_STATE',
  'android.permission.POST_NOTIFICATIONS',
  // Songs on the phone; saving a picture on Android 9 and older.
  'android.permission.READ_MEDIA_AUDIO',
  'android.permission.WRITE_EXTERNAL_STORAGE up to 28',
  // Playing and downloading in the background.
  'android.permission.FOREGROUND_SERVICE',
  'android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK',
  'android.permission.FOREGROUND_SERVICE_DATA_SYNC',
  'android.permission.RECEIVE_BOOT_COMPLETED',
  'android.permission.WAKE_LOCK',
  // Its own updates.
  'android.permission.REQUEST_INSTALL_PACKAGES',
  'android.permission.UPDATE_PACKAGES_WITHOUT_USER_ACTION',
  'androidx.car.app.MEDIA_TEMPLATES',
  // A Listen Together room's QR code; naming a song that plays (ours).
  'android.permission.CAMERA',
  'android.permission.RECORD_AUDIO',
  // androidx.core's, for the app's own receivers.
  'com.xern.xrnzic.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION',
]);

/** The permissions in `aapt2 dump permissions`' output, each with the last Android it is asked on. */
export function asked(dump) {
  return dump.split('\n').filter((l) => l.startsWith('uses-permission')).map((l) => {
    const name = l.match(/ name='([^']+)'/)?.[1];
    if (!name) throw new Error(`unreadable: ${l}`);
    const last = l.match(/ maxSdkVersion='(\d+)'/)?.[1];
    return last ? `${name} up to ${last}` : name;
  });
}

/** What an APK asks for beyond the list. None at all means the dump was not read, not a modest app. */
export function beyond(dump) {
  const list = asked(dump);
  if (!list.length) throw new Error('no permissions found in the APK');
  return list.filter((p) => !ALLOWED.has(p));
}

/** A program of the SDK's newest build tools. */
export function tool(name) {
  const tools = path.join(process.env.ANDROID_HOME ?? path.join(os.homedir(), 'Android/Sdk'), 'build-tools');
  const newest = fs.readdirSync(tools).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).at(-1);
  return path.join(tools, newest, name);
}

/** Throws when `apk` asks for more than the list. */
export function check(apk) {
  const more = beyond(execFileSync(tool('aapt2'), ['dump', 'permissions', apk], { encoding: 'utf8' }));
  if (more.length) throw new Error(`${path.basename(apk)} asks for ${more.join(', ')}, which xrnzic hasn't asked for before. If that is meant, add it to scripts/xrnzic/permissions.mjs.`);
}

if (process.argv[1] === import.meta.filename) {
  const files = process.argv.slice(2);
  if (!files.length) { console.error('usage: permissions.mjs <apk>...'); process.exit(2); }
  try {
    files.forEach(check);
  } catch (e) { console.error(e.message); process.exit(1); }
}
