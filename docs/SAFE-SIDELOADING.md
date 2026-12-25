# Is it safe to sideload Gould?

Gould is distributed as an Android APK from the project's GitHub Releases. The
latest official release is Gould 0.19.0. Version 0.20.0 is under development
and has not been officially released. Install only the APK linked from the
[official release page](https://github.com/stokonn/Gould/releases/tag/v0.19.0);
avoid third-party mirrors and APK repackaging sites.

Before updating, export a backup in **Settings → Data & Storage** and keep it
somewhere outside Gould. The APK uses application ID `com.opus.piano` and
requires Android 11 (API 30) or newer. Install it over the existing compatible
Gould/Goldberg app. If Android reports a signing or version mismatch, stop and
keep the installed app; do not uninstall to bypass the check.

For the latest official 0.19.0 APK (`Gould-0.19.0-release.apk`), compare its
SHA-256 with the release record before installing:

```text
7d9a329e97250329da9d6654b1dcf638b4f78ffd03df0088af8199c475c38420
```

The signed file is 20,156,391 bytes. You can calculate a downloaded file's hash
with `sha256sum Gould-0.19.0-release.apk` on Linux/macOS or
`Get-FileHash Gould-0.19.0-release.apk -Algorithm SHA256` in PowerShell. The
expected hash is also published in [release verification](releases/GOULD-0.19.md).

Android may show an installation warning because the APK is installed outside
Google Play. That warning does not verify the file's source; use the official
release link and hash above. Do not grant unrelated permissions to complete an
install. Gould does not require practice data, microphone recordings or backup
files to be uploaded to install or update the app.

## Compatibility and data

- Android 11 / API 30 is the minimum for 0.19.0 and for the unreleased 0.20.0
  development source. Android 8–10 cannot install these versions; their
  existing installations and data are not changed by a failed install.
- The package remains `com.opus.piano`, and the official release uses the
  trusted project signing identity. Do not uninstall if an update is rejected.
- A backup is a safety copy, not a substitute for verifying the downloaded APK.
  JSON backups exclude recording bytes; media exports are a separate explicit
  action.
- The 0.19.0 official APK was verified statically (signature, package metadata,
  archive integrity) but was not installed by an agent. Owner physical-device
  acceptance remains pending; see the linked release verification.
- The 0.20.0 development APK is not an official release and is not a public
  download. Its static verification evidence is in
  [the 0.20.0 development notes](releases/GOULD-0.20.md). Installation, launch,
  instrumentation and visual review for 0.20.0 remain unverified.

created by stokonn with love <3
