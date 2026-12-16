# TireOps para Android (tablet del taller)

App nativa hecha con **Capacitor 9** que empaqueta el build del frontend adentro del APK (no es
una web remota ni una PWA). Habla con el mismo backend de producción que la app de escritorio.

## Dónde vive cada cosa

| Qué | Dónde |
|-----|-------|
| Proyecto Capacitor (config, deps) | `mobile/` (`capacitor.config.json`, `package.json`) |
| Proyecto Android (Gradle) | `mobile/android/` |
| Plugin nativo propio (updater + impresión) | `mobile/android/app/src/main/java/com/tireops/app/TireOpsNativePlugin.java` |
| Lado web del plugin | `frontend/src/platform/` (`tireopsNative.js`, `androidUpdater.js`) y `frontend/src/utils/platform.js` |
| Build del frontend para Android | `npm run build:android` en `frontend/`, sale a `mobile/www/` (generado, gitignoreado) |
| Script del APK firmado | `mobile/scripts/build-apk.ps1` |

## Cómo se compara con escritorio

| | Escritorio (Electron) | Android (Capacitor) |
|---|---|---|
| Origen de la app | `file://` + HashRouter | `https://localhost` + BrowserRouter |
| API | `VITE_API_URL` absoluta en `build:electron` | la misma, en `build:android` |
| Updater | electron-updater + `latest.yml` de GitHub Releases | `androidUpdater.js` lee la API de GitHub Releases, baja el `.apk` del release más nuevo que lo tenga y se lo pasa al instalador del sistema (FileProvider + `REQUEST_INSTALL_PACKAGES`) |
| Impresión | `window.print()` en una ventana hija | `printHtml` nativo: el mismo HTML del comprobante en un WebView aparte, mandado al `PrintManager` (diálogo de impresión de Android) |
| UI del updater | `UpdaterModal` | la misma (`useUpdater` usa el adaptador de Android con la misma forma que `window.electronAPI`) |

La impresión respeta la misma configuración que el resto de la app: todo pasa por
`usePrintEngine`, así que `autoPrint` y las reimpresiones se comportan igual que en escritorio.
Igual que en la web, Android no informa si el papel salió: se dice "enviado a impresión".

## Versionado

- `versionName` = `version` del `package.json` del **raíz** (el mismo que el tag y el instalador
  de escritorio). `versionCode` = `MAJOR*10000 + MINOR*100 + PATCH` (2.5.0 → 20500).
- El updater sólo considera releases que tengan un asset `.apk`. Un release sólo de escritorio
  no le ofrece nada a la tablet.

## Firma

- Keystore de release FUERA del repo: `C:/Users/Lunatico/tireops-android/tireops-release.jks`,
  alias `tireops`. `keystore.properties` (misma carpeta) sólo tiene la ruta y el alias.
- La contraseña nunca va en un archivo de texto: Gradle la lee de `TIREOPS_KS_PASS`.
  `build-apk.ps1` la pide por consola si no está seteada (o la lee de `keystore-pass.dpapi`, cifrada
  con DPAPI para el usuario de Windows, si ese archivo existe).
- **Si se pierde el keystore, la tablet no acepta más actualizaciones** (Android exige la misma
  firma): hay que desinstalar e instalar de cero. Guardar el `.jks` y la contraseña en Bitwarden.

## Armar un release con APK

1. Subir la versión en `package.json` del raíz y del frontend (deben coincidir con el tag).
2. Taggear y pushear el tag (`release.yml` arma el instalador de escritorio y deja el draft).
3. `powershell -File mobile/scripts/build-apk.ps1` → `mobile/dist/TireOps-X.Y.Z.apk`.
4. `gh release upload X.Y.Z mobile/dist/TireOps-X.Y.Z.apk` y publicar el draft.

El APK no se arma en el CI porque necesitaría el keystore como secreto del repo; queda pendiente
si se quiere automatizar.

## Instalar en la tablet (primera vez)

1. En la tablet, abrir el link del `.apk` del release (GitHub Releases) y descargarlo.
2. Android pide permitir "Instalar apps desconocidas" para el navegador: habilitarlo.
3. Instalar y abrir TireOps. Las siguientes versiones llegan solas por el actualizador (botón de
   actualización en el menú lateral); la primera vez que se actualiza, Android pide el mismo
   permiso para TireOps.

## CORS

Capacitor sirve la app en `https://localhost`, y el WebView manda ese `Origin` al backend. Tiene
que estar en `CORS_ORIGINS` (Vercel, proyecto del backend) junto a los orígenes web.

## Desarrollo

```bash
cd frontend && npm run build:android     # web → mobile/www
cd ../mobile && npx cap sync android     # copia www al proyecto Android
cd android && gradlew.bat assembleDebug  # APK debug (JAVA_HOME = jbr de Android Studio)
```

- **Requiere Java 21.** Capacitor 9 compila con `source 21`; con el JDK 17 del sistema Gradle
  falla con "invalid source release: 21". `build-apk.ps1` usa el `jbr` de Android Studio (o
  `TIREOPS_JAVA_HOME` si está seteada); a mano, apuntar `JAVA_HOME` ahí antes de `gradlew`.
- SDK: compile/target 37, mínimo 26 (Android 8).

## Gotchas

- **El WebView de impresión no está en pantalla.** `View.postDelayed` sobre una vista que no
  está adjunta a ninguna ventana queda encolado hasta que se adjunte, o sea nunca: la impresión
  se colgaba con el botón deshabilitado. Los timers del plugin usan un `Handler` del main looper.
- Sin impresora configurada, el diálogo de Android ofrece "Guardar como PDF". Para la impresora
  del taller hace falta su servicio de impresión (Mopria o el plugin de la marca) instalado.

## Probar el actualizador

1. Con la versión X.Y.Z publicada (release con el `.apk`), bajar a mano la versión del
   `package.json` del raíz (por ejemplo a 2.4.9), correr `build-apk.ps1` y revertir el cambio.
2. Instalar ese APK viejo en el emulador: `adb install -r -d TireOps-2.4.9.apk`.
3. Abrir la app: tiene que aparecer el aviso de versión nueva; descargar e instalar. La primera
   vez Android pide "Instalar apps desconocidas" para TireOps.
