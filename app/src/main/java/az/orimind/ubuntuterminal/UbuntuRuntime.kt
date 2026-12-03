package az.orimind.ubuntuterminal

import android.content.Context
import android.os.Build
import android.os.StatFs
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

internal enum class RuntimeMode { ANDROID, UBUNTU }

internal enum class InstallPhase {
    NOT_INSTALLED, DOWNLOADING, VERIFYING, EXTRACTING, CONFIGURING, READY, FAILED
}

internal data class UbuntuInstallState(
    val supported: Boolean,
    val installed: Boolean,
    val phase: InstallPhase,
    val progress: Float? = null,
    val detail: String = "",
    val downloadedBytes: Long = 0,
    val totalBytes: Long = 0,
    val error: String? = null
)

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
        const val MIN_FREE_BYTES = 220L * 1024 * 1024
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
    private val marker get() = File(rootfs, ".ubuntu-terminal-ready")

    val supported: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" } &&
            proot.isFile && prootLoader.isFile && bundledTalloc.isFile

    val installed: Boolean
        get() = supported && marker.readTextOrNull() == ROOTFS_SHA256 &&
            File(rootfs, "etc/os-release").isFile && File(rootfs, "bin/bash").isFile

    fun state(): UbuntuInstallState = UbuntuInstallState(
        supported = supported,
        installed = installed,
        phase = if (installed) InstallPhase.READY else InstallPhase.NOT_INSTALLED,
        detail = when {
            installed -> "Ubuntu 24.04.5 LTS hazırdır"
            supported -> "Ubuntu hələ quraşdırılmayıb"
            else -> "Bu MVP yalnız arm64-v8a cihazlarını dəstəkləyir"
        }
    )

    suspend fun install(update: (UbuntuInstallState) -> Unit) {
        check(supported) { "PRoot bu cihaz üçün mövcud deyil. arm64-v8a tələb olunur." }
        check(StatFs(base.parentFile!!.absolutePath).availableBytes >= MIN_FREE_BYTES) {
            "Ubuntu üçün ən azı 220 MB boş yer lazımdır."
        }

        base.mkdirs()
        downloads.mkdirs()
        try {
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
            File(staging, ".ubuntu-terminal-ready").writeText(ROOTFS_SHA256)
            check(File(staging, "etc/os-release").isFile && File(staging, "bin/bash").isFile) {
                "Rootfs natamam çıxarıldı"
            }
            publishStaging()
            archive.delete()
            update(
                UbuntuInstallState(
                    supported = true,
                    installed = true,
                    phase = InstallPhase.READY,
                    progress = 1f,
                    detail = "Ubuntu hazırdır · ${result.files} fayl"
                )
            )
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
                    error = throwable.stackTraceToString()
                )
            )
            throw throwable
        }
    }

    fun reset() {
        check(!rootfs.canonicalPath.isBlank())
        rootfs.deleteRecursively()
        staging.deleteRecursively()
        backup.deleteRecursively()
        archive.delete()
        File(archive.path + ".part").delete()
    }

    fun hostPath(guestPath: String): File = File(rootfs, guestPath.trimStart('/'))

    fun processBuilder(
        guestArgv: List<String>,
        workingDirectory: String = "/root"
    ): ProcessBuilder {
        check(installed) { "Ubuntu quraşdırılmayıb" }
        prepareRuntimeFiles()
        val command = mutableListOf(
            proot.absolutePath,
            "--kernel-release=6.2.1-PRoot-Distro",
            "--link2symlink",
            "--kill-on-exit",
            "--root-id",
            "--rootfs=${rootfs.absolutePath}",
            "--cwd=$workingDirectory",
            "--bind=/dev",
            "--bind=/proc",
            "--bind=/sys",
            "--bind=${File(rootfs, "tmp").absolutePath}:/dev/shm",
            "/usr/bin/env",
            "-i",
            "HOME=/root",
            "USER=root",
            "LOGNAME=root",
            "SHELL=/bin/bash",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "TERM=xterm-256color",
            "LANG=C.UTF-8",
            "TMPDIR=/tmp",
            "DEBIAN_FRONTEND=noninteractive"
        )
        command += guestArgv
        return ProcessBuilder(command).redirectErrorStream(false).apply {
            environment()["LD_LIBRARY_PATH"] = "${nativeDir.absolutePath}:${localLib.absolutePath}"
            environment()["PROOT_LOADER"] = prootLoader.absolutePath
            environment()["PROOT_TMP_DIR"] = tmp.absolutePath
            environment()["PROOT_NO_SECCOMP"] = "1"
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
        connection.setRequestProperty("User-Agent", "UbuntuTerminalAndroid/0.3")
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
        val resolv = File(etc, "resolv.conf")
        resolv.delete()
        resolv.writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(etc, "hostname").writeText("ubuntu-android\n")
        File(destination, "root").mkdirs()
        File(destination, "tmp").apply { mkdirs(); setWritable(true, false) }
        File(destination, "root/.bashrc").appendText(
            "\nexport PS1='\\[\\e[38;5;208m\\]root@ubuntu\\[\\e[0m\\]:\\[\\e[34m\\]\\w\\[\\e[0m\\]# '\n" +
                "export TERM=xterm-256color\n"
        )
        prepareRuntimeFiles()
    }

    private fun prepareRuntimeFiles() {
        localLib.mkdirs()
        tmp.mkdirs()
        File(rootfs, "tmp").mkdirs()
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
