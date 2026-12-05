# Ubuntu Terminal Android

Kotlin və Jetpack Compose ilə hazırlanmış, PRoot daxilində lokal Ubuntu terminalı işlədən Android tətbiqi.

## Hazırkı dürüst status: MVP 0.3.1

Tətbiq Android shell rejimi və Ubuntu Base 24.04.5 LTS üçün PRoot əsaslı Ubuntu rejimi təqdim edir. Bu, root tələb etməyən userspace Linux mühitidir; real VM, xüsusi Linux kernel-i və ya həqiqi chroot deyil.

MVP 0.3.1 `curl: command not found`, `pip: command not found`, uğurlu pipeline-ın səhv kimi jurnala yazılması və shell xəta mətninin təsadüfən komanda kimi icra edilməsi problemlərini düzəldir.

## Quraşdırmada hazır gələn Ubuntu alətləri

Ubuntu quraşdırılması və ya əvvəlki MVP 0.3 rootfs-in tamamlanması zamanı bunlar `apt` ilə quraşdırılır:

- CA sertifikatları və `curl`
- Python 3, `pip3` və rahatlıq üçün `python`/`pip` keçidləri
- `tar`, `gzip`, `xz-utils`
- Git və OpenSSH client
- `less` və `procps`

OpenCode-un rəsmi quraşdırma komandası üçün lazım olan `bash`, `curl`, `tar`, CA sertifikatları və ARM64 glibc Ubuntu mühiti beləliklə mövcud olur:

```bash
curl -fsSL https://opencode.ai/v2/install | bash
```

## İşləyən funksiyalar

- Android `/system/bin/sh` rejimi
- Ubuntu 24.04.5 LTS üçün PRoot rejimi
- Ubuntu Base arxivinin endirilməsi və SHA-256 yoxlaması
- Mövcud MVP 0.3 rootfs-i yenidən endirmədən core paketlərlə tamamlamaq
- `apt`, `bash`, `curl`, Python, pip, Git və SSH client
- Pipeline əmrləri üçün `pipefail`, yəni soldakı komanda tapılmasa nəticə saxta `Exit 0` olmur
- Android rejimində yazılan Ubuntu yönümlü əmrlərin Ubuntu rejiminə ağıllı yönləndirilməsi
- Shell xəta çıxışının komanda kimi təsadüfən yenidən icrasının qarşısının alınması
- Canlı stdout və stderr axını
- Komanda tarixçəsi, `cd`, `clear`, stdin və prosesi dayandırmaq
- Komanda xətaları, quraşdırma xətaları və tətbiq çökmələri üçün qalıcı jurnal
- Ayrı xəta və bütün jurnalın kopyalanması

## Yeniləmə qaydası

MVP 0.3-dən 0.3.1-ə keçəndə tətbiq mövcud Ubuntu rootfs-i aşkar edir və quraşdırma kartında paketlərin tamamlanmasını təklif edir. Ubuntu arxivini yenidən endirmək tələb olunmur, amma paketlər internetdən endirilir. Ən azı 650 MB boş yer saxlayın.

## Məhdudiyyətlər

- Hazırda yalnız `arm64-v8a` dəstəklənir.
- Ubuntu rootfs və paketlər ilk quraşdırmada internetdən endirilir.
- `systemd`, Docker, kernel modulları, mount və kernel-level funksiyalar PRoot daxilində gözlənilmir.
- Əsl PTY hələ yoxdur. `nano`, `vim`, `top`, parol promptları, ox düymələri və tam ekran TUI tətbiqləri tam stabil olmaya bilər.
- Qlobal `pip install` rahatlığı üçün disposable rootfs daxilində `PIP_BREAK_SYSTEM_PACKAGES=1` verilir. İzolyasiya lazım olanda `python3 -m venv` istifadə etmək daha düzgündür.
- Build CI-də yoxlanır; Ubuntu sessiyasının yekun uyğunluğu real ARM64 Android cihazında təsdiqlənməlidir.

## Test komandaları

```bash
cat /etc/os-release
curl --version
python3 --version
pip --version
git --version
curl -fsSL https://opencode.ai/v2/install | bash
opencode --version
```

`pip install` təkbaşına natamam komandadır. Paket adı verilməlidir, məsələn:

```bash
pip install requests
```

## Build

CI PRoot ARM64 runtime fayllarını rəsmi Termux paket deposundan sabit versiya və SHA-256 ilə götürür, sonra debug APK yaradır:

```bash
bash scripts/fetch-proot-runtime.sh
gradle --no-daemon :app:assembleDebug
```

APK yolu:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## Təhlükəsizlik

- Ubuntu rootfs HTTPS ilə Canonical-dan endirilir və sabit SHA-256 ilə yoxlanır.
- PRoot və asılılıqları rəsmi Termux paket reposundan endirilir və build zamanı SHA-256 ilə yoxlanır.
- Tar çıxarıcısı rootfs-dən kənara çıxan path traversal girişlərini rədd edir.
- Tətbiq Android sandbox daxilində işləyir və root icazəsi istəmir.

## Lisenziyalar

Üçüncü tərəf komponentlərinin mənbə və lisenziyaları `THIRD_PARTY_NOTICES.md` faylında qeyd olunub.
