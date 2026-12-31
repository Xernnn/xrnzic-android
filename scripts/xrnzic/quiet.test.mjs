// What is found out in the background comes at any hour and can wait: it never makes a sound.
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";

const service = new URL("../../androidApp/src/main/java/com/simohypers/limusic/service/", import.meta.url);

test("a new version and a followed artist's release are told without a sound", () => {
  const update = readFileSync(new URL("update/UpdateCheckWorker.kt", service), "utf8");
  assert.match(update, /NotificationManager\.IMPORTANCE_LOW/);
  assert.doesNotMatch(update, /NotificationManager\.IMPORTANCE_(DEFAULT|HIGH)/);

  const artists = readFileSync(new URL("test/notification/NotificationHandler.kt", service), "utf8");
  const channel = artists.slice(artists.indexOf("fun createNotificationChannel("), artists.indexOf("BLOG_CHANNEL_ID"));
  assert.match(channel, /val importance = NotificationManager\.IMPORTANCE_LOW/);
  // The channel an older version made is made quiet too.
  assert.match(channel, /\?\.importance != NotificationManager\.IMPORTANCE_LOW/);
});
