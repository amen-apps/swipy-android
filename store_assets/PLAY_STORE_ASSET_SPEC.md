# Swipy Google Play Console Asset & Release Specification

## 1. App Icon Assets
- **Source Asset**: `1796730008629_2.png` (1024x1024 golden "S" + "Swipy" mark on matte charcoal rounded square with subtle gold rim)
- **Google Play Store Hi-Res Icon**: `store_assets/play_store_icon_512.png`
  - Dimensions: `512 x 512 px`
  - Format: 32-bit RGB PNG (full-bleed opaque, no baked-in rounded transparent corners; Google Play Console dynamically applies corner rounding and drop shadow)
- **Android Adaptive Icons** (`mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml`):
  - Background layer: `@drawable/ic_launcher_background` (full-bleed matte charcoal gradient `#262627` → `#1A1B1D` → `#111214`)
  - Foreground layer: `@mipmap/ic_launcher_foreground` (`108dp` canvas across `mdpi`–`xxxhdpi` with golden "S" + "Swipy" emblem centered inside the `66dp` safe zone so Circle, Squircle, Rounded Square, Teardrop, and Cylinder masks never clip the logo)
- **Legacy Icons** (`mipmap-mdpi` through `mipmap-xxxhdpi`):
  - `ic_launcher.png`: Rounded-square launcher icon
  - `ic_launcher_round.png`: Circular launcher icon with subtle gold inner ring

## 2. Play Store Listing Metadata
- **Installed App Name (`@string/app_name`)**: `Swipy`
- **Google Play Store Title (`@string/play_store_app_name`)**: `Swipy - Gallery Cleaner`
- **Developer / Store Name (`@string/developer_name`)**: `Amen DevOps`
- **Application ID / Package Name**: `com.swipy.gallery.cleaner.photos`
- **Initial Release Version**: `versionCode = 1`, `versionName = "1.0.0"`
- **Support URL**: `https://amen-apps.github.io/`
- **Developer Email**: `amen.devops@gmail.com`
- **Developer Phone**: `+9647714009109`
- **GitHub URL**: `https://github.com/amen-apps/swipy-android/releases/tag/UPDATE`
- **Privacy Policy URL**: `https://github.com/amen-app/swipy-android/Privacy`

## 3. Release App Bundle (`.aab`) Signing Setup
Create a `keystore.properties` file in the project root (do not commit to VCS):
```properties
storeFile=/path/to/swipy-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```
Then build the signed Play Store bundle via `./gradlew bundleRelease` (output in `app/build/outputs/bundle/release/app-release.aab`).
