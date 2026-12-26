# ocnotes-android

<p align="center">
  <a href="README.es.md">Español</a> |
  <a href="README.md">English</a>
</p>

![release](https://img.shields.io/github/v/release/gnacho/ocnotes-android)

Cliente Android nativo de [ocnotes](https://github.com/gnacho/ocnotes), la app de notas para OpenCloud.

Kotlin + Jetpack Compose + MVVM. Usa la [API REST v1.4 de Nextcloud Notes](https://github.com/nextcloud/notes/blob/main/docs/api/v1.md), que ocnotes implementa, así que funciona con ocnotes y con cualquier servidor de Nextcloud Notes.

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-list-es-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-list-es-light.png">
    <img alt="Lista de notas agrupada por fecha, con favoritas y categorías" src="assets/screenshot-list-es-light.png" width="240">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-editor-es-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-editor-es-light.png">
    <img alt="Nota abierta en el editor Markdown" src="assets/screenshot-editor-es-light.png" width="240">
  </picture>
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="assets/screenshot-preview-es-dark.png">
    <source media="(prefers-color-scheme: light)" srcset="assets/screenshot-preview-es-light.png">
    <img alt="La misma nota en la vista previa de Markdown" src="assets/screenshot-preview-es-light.png" width="240">
  </picture>
</p>

<p align="center"><sub>Hechas en un emulador contra un servidor simulado con datos inventados. Siguen tu tema claro u oscuro.</sub></p>

## Instalación

Android 10 o posterior.

- **Cliente F-Droid** (F-Droid, Droid-ify, Neo Store...): añade el repositorio
  de las apps de cloudless.club, `https://fdroid.cloudless.club/repo`, con la
  huella `A48781F4D34B36BD22F64093BEFD5AA184047E42388758EFD7167FD224176F4A`,
  o abre [este enlace](fdroidrepos://fdroid.cloudless.club/repo?fingerprint=a48781f4d34b36bd22f64093befd5aa184047e42388758efd7167fd224176f4a)
  desde el móvil. Se mantiene en
  [gnacho/cloudless-fdroid](https://github.com/gnacho/cloudless-fdroid).
- **APK**: descárgalo de [la última release](../../releases/latest).

Los dos son el mismo APK firmado con la misma llave, así que puedes pasar de uno
a otro sin reinstalar.

## Características

- Inicio de sesión con la URL del servidor, el usuario y un token de aplicación.
- Sincronización de notas pensada para funcionar sin conexión, con
  actualizaciones incrementales (marca `pruneBefore`) y copia local; las
  ediciones se aplican al momento y se envían después al servidor.
- Lista de notas agrupada por fecha, con favoritas y categorías; vistas Todas y
  Favoritas y un menú lateral con cada categoría.
- Editor Markdown con formato en vivo y vista previa.
- Papelera: restaurar notas o borrarlas para siempre.
- Ajustes: tema (sistema, claro u oscuro) e intervalo de sincronización.
- Sincronización periódica en segundo plano con WorkManager.
- En inglés y en español.

## Compilar

Necesita JDK 17 y el Android SDK (compileSdk 37).

```
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

## Licencia

AGPL-3.0. Consulta [LICENSE](LICENSE).
