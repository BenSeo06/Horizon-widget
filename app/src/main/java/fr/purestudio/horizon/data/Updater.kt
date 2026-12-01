package fr.purestudio.horizon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as SysSettings
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import fr.purestudio.horizon.BuildConfig
import fr.purestudio.horizon.R
import fr.purestudio.horizon.ui.MainActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.TimeUnit

/** Mises a jour depuis les Releases GitHub : verification, telechargement automatique, installation. */
object Updater {
    private const val WORK = "horizon_updates"
    private const val CHANNEL = "updates"
    private const val NOTIF_ID = 4242
    const val EXTRA_INSTALL = "install_update"

    private fun dir(ctx: Context) = File(ctx.cacheDir, "updates").apply { mkdirs() }

    fun apkFile(ctx: Context, versionCode: Int) = File(dir(ctx), "Horizon-$versionCode.apk")

    /** APK deja telecharge et plus recent que la version installee, s'il existe. */
    fun readyApk(ctx: Context): File? =
        dir(ctx).listFiles()
            ?.mapNotNull { f -> f.name.removePrefix("Horizon-").removeSuffix(".apk").toIntOrNull()?.let { it to f } }
            ?.filter { it.first > BuildConfig.VERSION_CODE && it.second.length() > 0 }
            ?.maxByOrNull { it.first }?.second

    fun cleanup(ctx: Context) {
        dir(ctx).listFiles()?.forEach { f ->
            val code = f.name.removePrefix("Horizon-").removeSuffix(".apk").toIntOrNull()
            if (code == null || code <= BuildConfig.VERSION_CODE) f.delete()
        }
    }

    suspend fun check(): UpdateInfo? = Repository.checkUpdate(BuildConfig.GITHUB_REPO)

    suspend fun download(ctx: Context, info: UpdateInfo, onProgress: (Float) -> Unit = {}): File? = withContext(Dispatchers.IO) {
        val url = info.apkUrl ?: return@withContext null
        val target = apkFile(ctx, info.versionCode)
        if (target.exists() && target.length() > 0) return@withContext target
        val tmp = File(target.path + ".part")
        try {
            var conn = URL(url).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.connectTimeout = 20000
            conn.readTimeout = 30000
            conn.setRequestProperty("User-Agent", "Horizon-Widget")
            // GitHub redirige vers son stockage : on suit manuellement si besoin
            var hops = 0
            while (conn.responseCode in 300..399 && hops < 5) {
                val next = conn.getHeaderField("Location") ?: break
                conn.disconnect()
                conn = URL(next).openConnection() as HttpURLConnection
                conn.setRequestProperty("User-Agent", "Horizon-Widget")
                hops++
            }
            if (conn.responseCode !in 200..299) return@withContext null
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            if (!tmp.renameTo(target)) return@withContext null
            target
        } catch (e: Exception) {
            tmp.delete()
            null
        }
    }

    fun canInstall(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || ctx.packageManager.canRequestPackageInstalls()

    fun unknownSourcesIntent(ctx: Context): Intent =
        Intent(SysSettings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(ctx: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", apk)
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** Lance l'installeur Android (l'utilisateur confirme d'un appui). */
    fun install(ctx: Context, apk: File) {
        if (!canInstall(ctx)) {
            ctx.startActivity(unknownSourcesIntent(ctx))
            return
        }
        ctx.startActivity(installIntent(ctx, apk))
    }

    fun schedule(ctx: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(ctx)
        if (!enabled) {
            wm.cancelUniqueWork(WORK)
            return
        }
        val req = PeriodicWorkRequestBuilder<UpdateWorker>(6, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.UNMETERED)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    fun notifyReady(ctx: Context, info: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Mises à jour", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val open = Intent(ctx, MainActivity::class.java)
            .putExtra(EXTRA_INSTALL, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, NOTIF_ID, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_mono)
            .setContentTitle("Horizon ${info.versionName} est prêt")
            .setContentText("Mise à jour téléchargée — appuyez pour l'installer")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, n)
    }
}

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val ctx = applicationContext
        if (!SettingsStore.load(ctx).autoUpdate) return Result.success()
        Updater.cleanup(ctx)
        val info = Updater.check() ?: return Result.retry()
        if (info.versionCode <= BuildConfig.VERSION_CODE) return Result.success()
        val already = Updater.apkFile(ctx, info.versionCode).exists()
        val apk = Updater.download(ctx, info) ?: return Result.retry()
        if (!already && apk.exists()) Updater.notifyReady(ctx, info)
        return Result.success()
    }
}
