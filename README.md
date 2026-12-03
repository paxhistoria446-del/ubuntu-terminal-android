# Ubuntu Terminal Android

Kotlin və Jetpack Compose ilə hazırlanmış mərhələli Android terminal layihəsi.

## Hazırkı dürüst status: MVP 0.1

Bu versiya Android-in lokal `/system/bin/sh` mühitində real komandaları icra edir. Hələ Ubuntu deyil və `apt`, `systemd`, Docker daxil deyil. Növbəti mərhələdə cihaz arxitekturasına uyğun PRoot binary və Ubuntu rootfs yükləyicisi əlavə ediləcək.

### İşləyən funksiyalar
- Lokal shell komandalarının icrası
- stdout və stderr-in ayrı tutulması
- Exit code göstərilməsi
- Xəta jurnalı
- Tam stack trace
- Xətanı clipboard-a kopyalama
- Terminal və jurnalın təmizlənməsi
- Material 3 / Jetpack Compose interfeysi

## Build

JDK 17 və Android SDK 35 tələb olunur.

```bash
gradle :app:assembleDebug
```

APK: `app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions hər push zamanı debug APK yaradır və artifact kimi saxlayır.

## Məhdudiyyətlər

Android sandbox səbəbilə bu MVP yalnız tətbiqin daxili qovluğunda işləyir. İnteraktiv TTY proqramları, Ubuntu paketləri və PRoot sonrakı mərhələnin işidir.
