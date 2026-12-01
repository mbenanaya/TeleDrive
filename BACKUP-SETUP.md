# Backing up an Android phone to a Telegram channel with TeleDrive

A setup plan for the Android app, written against this repo's current code.

---

## Short answers first

**Do I need one channel or one per category?**
**Use one channel.** TeleDrive keeps exactly one *active* drive at a time
(`storageChatId` is a single value in [UserPreferences.kt](shared/src/commonMain/kotlin/com/drdisagree/teledrive/domain/model/UserPreferences.kt#L5)),
and automatic backup only ever scans the drive that is currently active
([BackupRepositoryImpl.kt:74](shared/src/jvmCommonMain/kotlin/com/drdisagree/teledrive/data/repository/BackupRepositoryImpl.kt#L74)).
If you split photos, documents and downloads across three channels, only one of
them gets backed up automatically — the other two sit idle until you manually
switch drives. Separate categories with **folders inside the one drive**, not
with separate channels.

Multiple drives are for genuinely separate vaults (personal vs. work), where you
accept that only the active one auto-backs-up.

**Does auto backup exist?**
Yes, and it has two layers:

| Layer | What it catches | How it fires |
| --- | --- | --- |
| Instant backup | New **photos and videos** only | A MediaStore content observer plus a JobScheduler content-URI trigger ([MediaStoreWatcher.kt](android/src/main/java/com/drdisagree/teledrive/core/transfer/MediaStoreWatcher.kt), [MediaTriggerScheduler.kt](android/src/main/java/com/drdisagree/teledrive/core/transfer/MediaTriggerScheduler.kt)) |
| Catch-up sweep | **Everything** in your backup folders — documents, downloads, WhatsApp media, anything | A periodic WorkManager job ([ScheduledBackupWorker.kt](android/src/main/java/com/drdisagree/teledrive/core/transfer/ScheduledBackupWorker.kt)) |

This matters: a new PDF in `Download/` is **not** picked up instantly. It waits
for the next sweep. Set your interval accordingly.

---

## Before you start

- A Telegram account.
- Your own **api_id** and **api_hash** — see [Step 0](#step-0--get-your-api_id-and-api_hash) below.
- Decide **now** whether you want encryption — see [Step 5](#step-5-decide-on-encryption-before-the-first-upload).

---

## Step 0 — Get your api_id and api_hash

### Which API am I choosing?

You are not choosing. core.telegram.org lists three APIs, and TeleDrive has
already picked one for you:

| On core.telegram.org | Use it? | Why |
| --- | --- | --- |
| **Bot API** | No | Bots can't read a channel's full history the way TeleDrive needs, and bot uploads are capped at 50 MB. A BotFather token is **not** what the app asks for. |
| **Gateway API** | No | Unrelated — it sends SMS-style verification codes. |
| **Telegram API** (MTProto) | **Yes** | This is what **TDLib** speaks, and TeleDrive is built on TDLib. The "Telegram API" and "TDLib" sections of that page describe the same credentials. |

So: the **Telegram API**, used through TDLib. One registration gives you both
numbers.

### Getting them

1. Open <https://my.telegram.org> on a desktop browser. **Not** core.telegram.org —
   that site is documentation only and has no login.
2. Enter your phone in full international format (`+212...`). The login code
   arrives **inside the Telegram app**, as a message from the "Telegram" service
   chat — not by SMS. Check there if you think nothing arrived.
3. Click **API development tools**.
4. Fill the form:

   | Field | What to put |
   | --- | --- |
   | **App title** | Anything, e.g. `TeleDrive` |
   | **Short name** | 5–32 chars, letters/digits, e.g. `teledrive` |
   | **URL** | Leave blank |
   | **Platform** | **Android** (this is the "API type" radio list — it's only a label for Telegram's stats and restricts nothing) |
   | **Description** | Leave blank or one line |

5. Submit. The next page shows **App api_id** (a number, ~7–8 digits) and
   **App api_hash** (32 hex characters). Copy both.
6. Enter them in TeleDrive on first launch.

### Things that trip people up

- **The form is once-per-account.** Revisiting *API development tools* later just
  re-displays the same api_id/api_hash. There is no self-serve way to delete or
  regenerate them, so save them somewhere now.
- **"ERROR" on submit** with no explanation is common. Retry in a different
  browser, or wait a few hours — the page rate-limits new accounts and very new
  sessions. A brand-new Telegram account often has to age a day or two.
- **Treat the api_hash like a password.** Paired with your phone number and login
  code it identifies your client. Don't paste it into a public repo or issue —
  and don't reuse a pair you found in someone else's project, which is both
  against Telegram's terms and a fast route to a banned client.
- **Logging into my.telegram.org does not log you into TeleDrive.** It only
  issues credentials; you still sign in separately in [Step 1](#step-1--sign-in).

---

## Step 1 — Sign in

1. Open TeleDrive, enter the API ID and hash.
2. Sign in by phone + code, or tap **Sign in by QR code**. If Telegram is
   installed on the same phone, you get a **Confirm in Telegram** button instead
   of a code to scan.

## Step 2 — Grant permissions

The onboarding permission screen asks for:

- **Photos and videos** (`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`) — needed for
  DCIM, Pictures, Movies.
- **All files access** (`MANAGE_EXTERNAL_STORAGE`) — **grant this**. Without it
  you cannot back up `Documents/`, `Download/`, SD card folders, or app folders
  like `Android/media/com.whatsapp/`. Android routes this to a separate Settings
  page, not a normal dialog.
- **Notifications** — grant it, or you lose backup progress and failure alerts.

Also exempt TeleDrive from battery optimisation in Android settings. The sweep is
a WorkManager job; aggressive OEM battery managers (Xiaomi, Samsung, Oppo) will
delay or kill it.

## Step 3 — Let it create the channel

If the account has no TeleDrive channel yet, onboarding creates one private
channel for you, titled `TeleDrive`. Keep it. Do not post anything into it by
hand — the app stores each file's name, folder and flags in the message caption,
so manual captions get overwritten.

## Step 4 — Choose backup folders

Onboarding offers DCIM, Pictures and Movies. Accept those, then widen the list
afterwards in **Settings → Backup → Backup folders**, where you can add any path
with the folder picker.

A sensible single-channel set for a full phone backup:

```
/storage/emulated/0/DCIM            # camera
/storage/emulated/0/Pictures        # screenshots, app images
/storage/emulated/0/Movies
/storage/emulated/0/Download
/storage/emulated/0/Documents
/storage/emulated/0/Android/media/com.whatsapp   # WhatsApp media, no root needed
```

Backup folders are stored **per drive**, not globally
([ChannelRepositoryImpl.kt:201](shared/src/jvmCommonMain/kotlin/com/drdisagree/teledrive/data/repository/ChannelRepositoryImpl.kt#L201)) —
another reason to settle on one drive and configure it once.

Note: if **Automatic backup** is on and the folder list is empty, backup fails
outright with "No backup folders selected".

## Step 5 — Decide on encryption before the first upload

**Settings → Security → Encrypt uploads**, plus a recovery passphrase.

- On: the channel holds only sealed bytes, random file names, encrypted captions
  and an encrypted folder tree. Someone reading the channel learns file count,
  sizes and timestamps, nothing else.
- The content key is backed up into the channel itself, sealed with your
  passphrase (PBKDF2, 310k iterations). That is what lets you restore on a new
  phone.
- **There is no passphrase reset.** Set a hint, and keep the passphrase out of
  the hint.
- Turning it on later does not retro-encrypt what you already uploaded. Decide
  before the first big upload.

Related: **Encrypt thumbnails** (local cache) and biometric **App lock**.

## Step 6 — Configure automatic backup

**Settings → Backup**:

| Setting | Recommendation | Why |
| --- | --- | --- |
| **Automatic backup** | On | Master switch; everything below depends on it |
| **Back up new media instantly** | On | New photos/videos go up within seconds |
| **Backup interval** | `6 h` or `12 h` | Choices are 1, 2, 4, 6, 12, 24, 48 h. This is the sweep that catches documents and downloads, so don't leave it at 48 h if you care about non-media files |
| **Back up on Wi-Fi only** | On | The sweep waits for an unmetered network |
| **Only while charging** | Your call | Safer for battery, but pairs badly with a 1–2 h interval |
| **Skip files larger than** | `No limit` | Options: no limit, 100, 500, 1000, 2000, 4000 MB. TeleDrive splits oversized files across messages, so a 20 GB video works |
| **Exclusions** | Add your own | Files starting with `.` are excluded by default. Good additions: `*.tmp`, `.thumbnails`, `Android/data` cache paths |

Optional, in **Settings → Backup**: **Delete local copy after backup** removes a
file from the phone once it is stored and its hash still matches. Only turn this
on once you fully trust the setup.

## Step 7 — Run the first backup manually and watch it

Trigger a backup from Home rather than waiting for the schedule. The first run is
the big one — it uploads everything in the selected folders. Keep the phone on
Wi-Fi and charging, and expect it to take hours for a full gallery.

Transfers run as a parallel queue with pause/resume that survives reboots
(**Settings → Transfers → Concurrency**, default 2). Raise it to 3–4 on good
Wi-Fi; drop it to 1 if Telegram starts rate-limiting you.

## Step 8 — Organise inside the one channel

Create folders in the **Files** tab (Photos, Docs, WhatsApp, …) and move files
in. The folder tree lives in the app's index and in the caption manifest, not in
Telegram's own structure — one flat channel on Telegram's side, a proper tree in
the app.

Duplicate detection is by checksum, so re-uploading identical bytes never costs a
second copy.

## Step 9 — Verify you can actually restore

Do this once, now, while you still remember the passphrase:

1. Note your recovery passphrase somewhere safe and offline.
2. Install TeleDrive on a second device (or reinstall), sign in, enter the
   passphrase.
3. Confirm the whole drive comes back and one encrypted file opens.

An unverified backup is not a backup.

---

## Bringing existing files in

Already have files in another channel or Saved Messages? Forward them into your
TeleDrive channel and pull to refresh. Forwarding happens on Telegram's servers,
so nothing re-uploads, even for huge files. Caveats:

- Only messages sent **as documents** are picked up. Photos and videos sent the
  normal compressed way are skipped.
- Captions get replaced on the first rename/move/trash.
- No checksum is recorded, so duplicate detection cannot match them later.
- They land at the drive root, unencrypted. Move them into folders afterwards.

---

## Gotchas worth knowing up front

- **A file past Telegram's per-message cap becomes several messages.** Opening it
  in the Telegram app shows the parts. Only TeleDrive reassembles it.
- **Pausing a single-message upload restarts it** — TDLib cannot resume one.
  Split uploads resume at the last completed part; downloads always resume.
- **Renames don't rename the Telegram document.** The caption manifest is updated
  instead, and that is what a rebuild reads.
- **Streaming authenticates only the frames it plays.** Download the file when
  integrity matters more than starting fast.
- **Switching drives switches which one auto-backs-up.** If you ever add a second
  drive, remember that the one you left behind stops updating.

---

## If you still want per-category channels

You would be accepting manual work. The honest version of that plan:

1. Create drives via **Settings → Account → Storage channels → create another**.
2. Give each one its own backup folder set.
3. Accept that only the active drive backs up automatically, and switch drives
   manually on a routine — e.g. Photos daily, Documents weekly — triggering a
   backup by hand each time you switch.

Unless you need hard separation between vaults, one channel with folders is
strictly better.
