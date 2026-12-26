# ocnotes-android

<p align="center">
  <a href="README.md">English</a> |
  <a href="README.es.md">Español</a>
</p>

![release](https://img.shields.io/github/v/release/gnacho/ocnotes-android)

Native Android client for [ocnotes](https://github.com/gnacho/ocnotes), the notes app for OpenCloud.

Kotlin + Jetpack Compose + MVVM. It talks to the [Nextcloud Notes REST API v1.4](https://github.com/nextcloud/notes/blob/main/docs/api/v1.md) that ocnotes implements, so it works against ocnotes and any Nextcloud Notes server.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-list-en-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-list-en-light.png">
    <img alt="Note list grouped by date, with favourites and categories" src="assets/screenshot-list-en-light.png" width="240">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-editor-en-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-editor-en-light.png">
    <img alt="Note open in the Markdown editor" src="assets/screenshot-editor-en-light.png" width="240">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-preview-en-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-preview-en-light.png">
    <img alt="The same note in the Markdown preview" src="assets/screenshot-preview-en-light.png" width="240">
  </picture>
</p>

<p align="center"><sub>Taken on an emulator against a mock server with made-up data. They follow your light or dark theme.</sub></p>

## Install

Android 10 or later.

- **F-Droid client** (F-Droid, Droid-ify, Neo Store...): add the repository of
  the cloudless.club apps, `https://fdroid.cloudless.club/repo`, with the
  fingerprint `A48781F4D34B36BD22F64093BEFD5AA184047E42388758EFD7167FD224176F4A`,
  or open [this link](fdroidrepos://fdroid.cloudless.club/repo?fingerprint=a48781f4d34b36bd22f64093befd5aa184047e42388758efd7167fd224176f4a)
  on the phone. It is maintained in
  [gnacho/cloudless-fdroid](https://github.com/gnacho/cloudless-fdroid).
- **APK**: download it from [the latest release](../../releases/latest).

Both are the same APK signed with the same key, so you can move from one to the
other without reinstalling.

## Features

- Log in with your server URL, username and app token.
- Offline-first sync of notes with incremental updates (`pruneBefore` watermark)
  and a local store, plus optimistic edits pushed back to the server.
- Note list grouped by date, with favorites and categories; All / Favorites
  scopes and a drawer with every category.
- Markdown editor with live formatting and a rendered preview.
- Trash: restore or permanently delete notes.
- Settings: theme (system/light/dark) and sync interval.
- Background periodic sync via WorkManager.
- English and Spanish.

## Build

Requires JDK 17 and the Android SDK (compileSdk 37).

```
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

## License

AGPL-3.0. See [LICENSE](LICENSE).
