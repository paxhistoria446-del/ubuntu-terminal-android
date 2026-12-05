# Ubuntu Terminal Android

Kotlin və Jetpack Compose ilə hazırlanmış mərhələli Android terminal layihəsi.

## Hazırkı dürüst status: MVP 0.3

Bu branch Android shell terminalına əlavə olaraq Ubuntu Base 24.04.5 LTS üçün PRoot əsaslı quraşdırıcı və Ubuntu rejimi əlavə edir. Bu, root tələb etməyən userspace Linux mühitidir, real VM və ya kernel səviyyəli Ubuntu deyil.

MVP 0.3 ARM64 cihazlar üçündür və Ubuntu rootfs ilk açılışda Canonical-dan endirilir. CI debug APK build edir, amma PRoot sessiyası hələ real Android cihazında ayrıca test edilməlidir.

## İşləyən funksiyalar

- Android `/system/bin/sh` rejimi
- Ubuntu rejimi üçün PRoot runtime infrastrukturu
- Ubuntu Base 24.04.5 LTS endirilməsi
- SHA-256 yoxlaması
- Təhlükəsiz `tar.gz` çıxarılması
- Quraşdırma mərhələləri: endirmə, yoxlama, çıxarma, konfiqurasiya
- Android shell / Ubuntu runtime seçimi
- Canlı stdout və stderr axını
- Komanda tarixçəsi
- İşləyən prosesi dayandırmaq
- Sadə stdin göndərmə
- Xəta jurnalı
- Tətbiq çökəndə stack trace saxlanması
- Xətanı və bütün jurnalı clipboard-a kopyalama
- Modern Jetpack Compose terminal interfeysi

## Məhdudiyyətlər

- Hazırda yalnız `arm64-v8a` dəstəklənir.
- Ubuntu `systemd`, Docker, kernel modulları və real chroot kimi kernel-level funksiyalar işləməyə bilər.
- Terminal hələ əsl PTY istifadə etmir. Buna görə `nano`, `vim`, `top`, ox düymələri və tam ekran TUI proqramları tam düzgün işləməyə bilər.
- `apt` Ubuntu rejimi quraşdırıldıqdan sonra nəzəri olaraq işləməlidir, amma real cihaz testi tələb olunur.
- APK Play Store üçün deyil. PRoot səbəbilə `targetSdk` 28 saxlanılıb və lint-də `ExpiredTargetSdkVersion` söndürülüb.
- Ubuntu rootfs endirməsi təxminən 29 MB-dır, açıldıqdan sonra daha çox yer tutur. Tətbiq ən azı 220 MB boş yer yoxlayır.

## Build

JDK 17 və Android SDK 35 tələb olunur.

```bash
bash scripts/fetch-proot-runtime.sh
gradle :app:assembleDebug
```

APK yolu:

```bash
app/build/outputs/apk/debug/app-debug.apk
```

GitHub Actions hər push zamanı PRoot runtime fayllarını rəsmi Termux paket reposundan endirir, SHA-256 ilə yoxlayır, debug APK build edir və artifact kimi saxlayır.

## Ubuntu quraşdırma modeli

1. Tətbiq cihazın `arm64-v8a` olduğunu və PRoot runtime fayllarının mövcud olduğunu yoxlayır.
2. İstifadəçi Ubuntu quraşdırmanı başladır.
3. `ubuntu-base-24.04.5-base-arm64.tar.gz` Canonical-dan endirilir.
4. Arxiv SHA-256 ilə yoxlanır.
5. Rootfs müvəqqəti qovluğa çıxarılır.
6. `resolv.conf`, `hostname`, `/root`, `/tmp` və `.bashrc` hazırlanır.
7. Rootfs atomik şəkildə aktiv edilir.
8. Terminal Ubuntu rejimində PRoot ilə `/bin/bash -lc` komandaları işlədir.

## Növbəti mərhələlər

- Əsl PTY dəstəyi
- Daha yaxşı interaktiv shell sessiyası
- `x86_64` runtime dəstəyi
- Ubuntu quraşdırma sonrası smoke test düyməsi
- Real cihaz test nəticələrinin README-yə əlavə edilməsi
- Release APK-nın `main` branch-dən avtomatik paylaşılması
