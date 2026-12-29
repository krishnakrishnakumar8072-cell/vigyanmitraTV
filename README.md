# Vigyan Mitra TV

Android TV, Google TV aur Fire TV ke liye tvOS-style Liquid Glass home app. Kotlin + Jetpack Compose.

## GitHub par APK banana

1. github.com par **New repository** banao (naam jaise `vigyan-mitra-tv`).
2. **uploading an existing file** par click karo.
3. Is folder ke **andar** ki saari cheezein drag karo, `.github` folder bhi. Phir **Commit changes** dabao.
4. **Actions** tab kholo. "Build TV APK" chalega. Hara tick aane par APK taiyaar hai.
5. APK **Releases** page par milegi: `VigyanMitraTV.apk`.

`.github` folder na dikhe ya upload na ho, to repository mein **Add file > Create new file** dabao, naam mein
`.github/workflows/build-tv-apk.yml` likho aur us file ka poora text paste karo.

Repository **public** ho to TV ke Downloader app mein seedha yeh link chalega:

    https://github.com/YOUR_NAME/YOUR_REPO/releases/latest/download/VigyanMitraTV.apk

Har naye push par nayi APK banti hai aur purani ke upar install ho jati hai.

## Remote

| Button | Kaam |
|---|---|
| Left / Right | Apps badlo |
| Up | Video ka Watch button, phir Control Center |
| Down | All Apps aur channel ke naye videos |
| OK dabaye rakho | App ko upar wali row mein jodo ya hatao |
| Menu | Control Center |
| Back | Wapas |
| Laal / Hara / Peela / Neela | YouTube / Google / Files / Prime Video |

## Files

| File | Kaam |
|---|---|
| `MainActivity.kt` | Shuruaat, remote ke button, badi picture, panels |
| `HomeScreen.kt` | Home: hero, glass shelf, All Apps, videos |
| `Glass.kt` | Liquid Glass: blur, lens, chamakta kinaara |
| `FocusCard.kt` | tvOS focus: uthna, jhukna, roshni |
| `Panels.kt` | Control Center aur app menu |
| `FilesScreen.kt`, `Player.kt` | Files aur Media3 player |
| `ClockScreen.kt` | Flip clock |
| `Data.kt`, `Pictures.kt`, `AppState.kt` | Apps, channel feed, files, wallpaper, settings |

## Signing key (zaroori nahi)

`app/debug.keystore` ek aam test key hai, taaki har APK purani ke upar install ho. Apni private key use karni ho to
Settings > Secrets and variables > Actions mein yeh chaar secrets daalo: `SIGNING_KEY_BASE64`,
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`. Private key ki file repository mein kabhi mat daalo.

Clock font: Montserrat (SIL Open Font License, `app/src/main/assets/licenses`). Wallpapers is app ke liye hi banaye gaye hain.
