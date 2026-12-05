package az.orimind.ubuntuterminal

import android.content.Context
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

/**
 * Owns Ubuntu Base installation and builds commands for the bundled PRoot runtime.
 * Ubuntu is downloaded on demand, verified with SHA-256 and published atomically.
 */
internal class UbuntuRuntime(private val context: Context) {
    companion object {
        const val ROOTFS_URL =
            "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.5-base-arm64.tar.gz"
        const val ROOTFS_SHA256 = "a91d5a93010193712d346d761372b7c9db6dfcf093893161c64ca107f05914f2"
        const val ROOTFS_NAME = "ubuntu-base-24.04.5-base-arm64.tar.gz"
        const val MIN_FREE_BYTES = 650L * 1024 * 1024
        private const val INSTALL_SCHEMA = 2
        private const val INSTALL_ID = "$ROOTFS_SHA256|schema=$INSTALL_SCHEMA"
        private const val BOOTSTRAP_TIMEOUT_MS = 20L * 60L * 1000L
    }

    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    private val proot = File(nativeDir, "libproot.so")
    private val prootLoader = File(nativeDir, "libproot-loader.so")
    private val bundledTalloc = File(nativeDir, "libtalloc.so")
    private val base = File(context.filesDir, "ubuntu")
    val rootfs = File(base, "rootfs")
    private val staging = File(base, "rootfs.new")
    private val backup = File(base, "rootfs.old")
    private val downloads = File(base, "downloads")
    private val archive = File(downloads, ROOTFS_NAME)
    private val localLib = File(base, "lib")
    private val tmp = File(base, "tmp")
    private val bootstrapLog = File(base, "bootstrap.log")
    private val marker get() = File(rootfs, ".ubuntu-terminal-ready")

    val supported: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } &&
            proot.isFile && prootLoader.isFile && bundledTalloc.isFile

    val installed: Boolean
        get() = supported && marker.readTextOrNull() == INSTALL_ID && hasCoreRuntime(rootfs)

    fun state(): UbuntuInstallState = UbuntuInstallState(
        supported = supported,
        installed = installed,
        phase = if (installed) InstallPhase.READY else InstallPhase.NOT_INSTALLED,
        detail = when {
            installed -> "Ubuntu 24.04.5 LTS · curl, Python və pip hazırdır"
            supported && hasBaseRuntime(rootfs) -> "Ubuntu paketləri tamamlanmalıdır"
            supported -> "Ubuntu hələ quraşdırılmayıb"
            else -> "Bu versiya yalnız arm64-v8a cihazlarını dəstəkləyir"
        }
    )

    suspend fun install(update: (UbuntuInstallState) -> Unit) {
        check(supported) { "PRoot bu cihaz üçün mövcud deyil. arm64-v8a tələb olunur." }
        check(StatFs(base.parentFile!!.absolutePath).availableBytes >= MIN_FREE_BYTES) {
            "Ubuntu, curl, Python və pip üçün ən azı 650 MB boş yer lazımdır."
        }

        base.mkdirs()
        downloads.mkdirs()
        try {
            // Upgrade an existing MVP 0.3 rootfs in place. Users do not need to
            // download Ubuntu again just because the bootstrap schema changed.
            if (hasBaseRuntime(rootfs)) {
                update(progress(InstallPhase.CONFIGURING, null, "curl, Python və pip quraşdırılır"))
                prepareRuntimeFiles(rootfs)
                bootstrapCoreTools(rootfs, update)
                marker.writeText(INSTALL_ID)
                check(hasCoreRuntime(rootfs)) { "Əsas Ubuntu alətləri tam quraşdırılmadı" }
                update(readyState("Ubuntu yeniləndi · curl, Python və pip hazırdır"))
                return
            }

            download(update)
            currentCoroutineContext().ensureActive()
            update(progress(InstallPhase.VERIFYING, null, "SHA-256 yoxlanılır"))
            val actualHash = sha256(archive)
            check(actualHash.equals(ROOTFS_SHA256, ignoreCase = true)) {
                "SHA-256 uyğun deyil. Gözlənilən: $ROOTFS_SHA256, alınan: $actualHash"
            }

            staging.deleteRecursively()
            check(staging.mkdirs()) { "Müvəqqəti rootfs qovluğu yaradıla bilmədi" }
            update(progress(InstallPhase.EXTRACTING, 0f, "Ubuntu faylları çıxarılır"))
            val result = TarExtractor.extract(archive, staging) { done, total ->
                update(
                    progress(
                        InstallPhase.EXTRACTING,
                        if (total > 0) (done.toDouble() / total).toFloat().coerceIn(0f, 1f) else null,
                        "Fayllar çıxarılır"
                    )
                )
            }
            currentCoroutineContext().ensureActive()

            update(progress(InstallPhase.CONFIGURING, null, "Ubuntu hazırlanır"))
            configure(staging)
            prepareRuntimeFiles(staging)
            bootstrapCoreTools(staging, update)
            File(staging, ".ubuntu-terminal-ready").writeText(INSTALL_ID)
            check(hasCoreRuntime(staging)) { "Rootfs və ya əsas alətlər natamam quraşdırıldı" }
            publishStaging()
            archive.delete()
            update(readyState("Ubuntu hazırdır · ${result.files} fayl · curl, Python və pip"))
        } catch (throwable: Throwable) {
            staging.deleteRecursively()
            File(archive.path + ".part").delete()
            if (throwable is kotlinx.coroutines.CancellationException) throw throwable
            update(
                UbuntuInstallState(
                    supported = supported,
                    installed = installed,
                    phase = InstallPhase.FAILED,
                    detail = "Quraşdırma uğursuz oldu",
                    error = buildString {
                        appendLine(throwable.stackTraceToString())
                        if (bootstrapLog.isFile) {
                            appendLine()
                            appendLine("Son paket quraşdırma çıxışı:")
                            append(bootstrapLog.readText().takeLast(12_000))
                        }
                    }
                )
            )
            throw throwable
        }
    }

    fun reset() {
        check(rootfs.canonicalPath.startsWith(base.canonicalPath))
        rootfs.deleteRecursively()
        staging.deleteRecursively()
        backup.deleteRecursively()
        archive.delete()
        bootstrapLog.delete()
        File(archive.path + ".part").delete()
    }

    fun hostPath(guestPath: String): File = File(rootfs, guestPath.trimStart('/'))

    fun processBuilder(
        guestArgv: List<String>,
        workingDirectory: String = "/root"
    ): ProcessBuilder {
        check(installed) { "Ubuntu tam quraşdırılmayıb" }
        prepareRuntimeFiles(rootfs)
        return processBuilderFor(rootfs, guestArgv, workingDirectory)
    }

    private fun processBuilderFor(
        runtimeRoot: File,
        guestArgv: List<String>,
        workingDirectory: String = "/root"
    ): ProcessBuilder {
        val command = mutableListOf(
            proot.absolutePath,
            "--kernel-release=6.2.1-PRoot-Distro",
            "--link2symlink",
            "--kill-on-exit",
            "--root-id",
            "--rootfs=${runtimeRoot.absolutePath}",
            "--cwd=$workingDirectory",
            "--bind=/dev",
            "--bind=/proc",
            "--bind=/sys",
            "--bind=${File(runtimeRoot, "tmp").absolutePath}:/dev/shm",
            "/usr/bin/env",
            "-i",
            "HOME=/root",
            "USER=root",
            "LOGNAME=root",
            "SHELL=/bin/bash",
            "PATH=/root/.opencode/bin:/root/.local/bin:/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "LC_ALL=C.UTF-8",
            "TMPDIR=/tmp",
            "DEBIAN_FRONTEND=noninteractive",
            "PIP_BREAK_SYSTEM_PACKAGES=1"
        )
        command += guestArgv
        return ProcessBuilder(command).redirectErrorStream(false).apply {
            environment().clear()
            environment()["LD_LIBRARY_PATH"] = "${nativeDir.absolutePath}:${localLib.absolutePath}"
            environment()["PROOT_LOADER"] = prootLoader.absolutePath
            environment()["PROOT_TMP_DIR"] = tmp.absolutePath
            environment()["PROOT_NO_SECCOMP"] = "1"
        }
    }

    private suspend fun bootstrapCoreTools(
        runtimeRoot: File,
        update: (UbuntuInstallState) -> Unit
    ) {
        configure(runtimeRoot)
        prepareRuntimeFiles(runtimeRoot)
        bootstrapLog.parentFile?.mkdirs()
        bootstrapLog.delete()

        val script = """
            set -Eeuo pipefail
            export DEBIAN_FRONTEND=noninteractive
            export PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
            dpkg --configure -a
            apt-get -o Acquire::Retries=3 update
            apt-get -o Acquire::Retries=3 install -y --no-install-recommends \
              ca-certificates curl python3 python3-pip tar gzip xz-utils git openssh-client less procps
            apt-get clean
            install -d -m 0755 /usr/local/bin /root/.local/bin /root/.opencode/bin
            ln -sf /usr/bin/python3 /usr/local/bin/python
            ln -sf /usr/bin/pip3 /usr/local/bin/pip
            curl --version
            python3 --version
            python3 -m pip --version
        """.trimIndent()

        update(progress(InstallPhase.CONFIGURING, null, "Paket siyahısı və əsas alətlər quraşdırılır"))
        val process = processBuilderFor(runtimeRoot, listOf("/bin/bash", "-lc", script))
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.to(bootstrapLog))
            .start()
        val startedAt = System.currentTimeMillis()
        try {
            while (!process.waitFor(250, TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                check(System.currentTimeMillis() - startedAt < BOOTSTRAP_TIMEOUT_MS) {
                    "Ubuntu paketlərinin quraşdırılması 20 dəqiqəni keçdi"
                }
                delay(100)
            }
            val exitCode = process.exitValue()
            check(exitCode == 0) {
                val output = bootstrapLog.readTextOrNull()?.takeLast(12_000).orEmpty()
                "Ubuntu paketləri quraşdırıla bilmədi (exit $exitCode).\n$output"
            }
        } finally {
            if (process.isAlive) process.destroyForcibly()
        }
    }

    private suspend fun download(update: (UbuntuInstallState) -> Unit) {
        if (archive.isFile && sha256(archive).equals(ROOTFS_SHA256, ignoreCase = true)) {
            update(progress(InstallPhase.DOWNLOADING, 1f, "Əvvəlki yükləmə istifadə olunur"))
            return
        }
        archive.delete()
        val part = File(archive.path + ".part")
        part.delete()
        val connection = URL(ROOTFS_URL).openConnection() as HttpURLConnection
        connection.connectTimeout = 30_000
        connection.readTimeout = 60_000
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("User-Agent", "UbuntuTerminalAndroid/0.3.1")
        try {
            check(connection.responseCode in 200..299) { "Endirmə xətası: HTTP ${connection.responseCode}" }
            val total = connection.contentLengthLong
            var done = 0L
            var lastReport = 0L
            connection.inputStream.buffered(64 * 1024).use { input ->
                part.outputStream().buffered(64 * 1024).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        done += count
                        if (done - lastReport >= 128 * 1024) {
                            lastReport = done
                            update(
                                UbuntuInstallState(
                                    supported = true,
                                    installed = installed,
                                    phase = InstallPhase.DOWNLOADING,
                                    progress = if (total > 0) (done.toDouble() / total).toFloat().coerceIn(0f, 1f) else null,
                                    detail = "Ubuntu Base endirilir",
                                    downloadedBytes = done,
                                    totalBytes = total.coerceAtLeast(0)
                                )
                            )
                        }
                    }
                }
            }
            check(part.renameTo(archive)) { "Endirilmiş fayl saxlanıla bilmədi" }
        } finally {
            connection.disconnect()
        }
    }

    private fun configure(destination: File) {
        val etc = File(destination, "etc").apply { mkdirs() }
        File(etc, "resolv.conf").apply {
            delete()
            writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        }
        File(etc, "hostname").writeText("ubuntu-android\n")
        File(destination, "root").mkdirs()
        File(destination, "tmp").apply { mkdirs(); setReadable(true, false); setWritable(true, false); setExecutable(true, false) }
        File(destination, "usr/sbin").mkdirs()
        File(destination, "usr/sbin/policy-rc.d").apply {
            writeText("#!/bin/sh\nexit 101\n")
            setExecutable(true, false)
        }
        val profileDir = File(destination, "etc/profile.d").apply { mkdirs() }
        File(profileDir, "ubuntu-terminal.sh").writeText(
            "export PATH=\"/root/.opencode/bin:/root/.local/bin:\$PATH\"\n" +
                "export PIP_BREAK_SYSTEM_PACKAGES=1\n" +
                "export TERM=\"\${TERM:-xterm-256color}\"\n"
        )
        val bashrc = File(destination, "root/.bashrc")
        val markerLine = "# ubuntu-terminal-environment"
        if (!bashrc.readTextOrNull().orEmpty().contains(markerLine)) {
            bashrc.appendText(
                "\n$markerLine\n" +
                    "export PATH=\"/root/.opencode/bin:/root/.local/bin:\$PATH\"\n" +
                    "export PIP_BREAK_SYSTEM_PACKAGES=1\n" +
                    "export PS1='\\[\\e[38;5;208m\\]root@ubuntu\\[\\e[0m\\]:\\[\\e[34m\\]\\w\\[\\e[0m\\]# '\n" +
                    "export TERM=\"\${TERM:-xterm-256color}\"\n"
            )
        }
    }

    private fun prepareRuntimeFiles(runtimeRoot: File) {
        localLib.mkdirs()
        tmp.mkdirs()
        File(runtimeRoot, "tmp").mkdirs()
        val tallocSoname = File(localLib, "libtalloc.so.2")
        if (!tallocSoname.isFile || tallocSoname.length() != bundledTalloc.length()) {
            bundledTalloc.copyTo(tallocSoname, overwrite = true)
        }
    }

    private fun publishStaging() {
        backup.deleteRecursively()
        if (rootfs.exists()) check(rootfs.renameTo(backup)) { "Köhnə rootfs ehtiyatlana bilmədi" }
        if (!staging.renameTo(rootfs)) {
            if (backup.exists()) backup.renameTo(rootfs)
            error("Yeni rootfs aktivləşdirilə bilmədi")
        }
        backup.deleteRecursively()
    }

    private fun hasBaseRuntime(directory: File): Boolean =
        File(directory, "etc/os-release").isFile && File(directory, "bin/bash").isFile &&
            File(directory, "usr/bin/env").isFile && File(directory, "usr/bin/apt-get").isFile

    private fun hasCoreRuntime(directory: File): Boolean = hasBaseRuntime(directory) &&
        File(directory, "usr/bin/curl").isFile && File(directory, "usr/bin/python3").isFile &&
        File(directory, "usr/bin/pip3").isFile && File(directory, "usr/bin/tar").isFile

    private fun readyState(detail: String) = UbuntuInstallState(
        supported = true,
        installed = true,
        phase = InstallPhase.READY,
        progress = 1f,
        detail = detail
    )

    private fun progress(phase: InstallPhase, fraction: Float?, detail: String) = UbuntuInstallState(
        supported = supported,
        installed = installed,
        phase = phase,
        progress = fraction,
        detail = detail
    )

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).buffered(64 * 1024).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun File.readTextOrNull(): String? = runCatching { readText().trim() }.getOrNull()
}
