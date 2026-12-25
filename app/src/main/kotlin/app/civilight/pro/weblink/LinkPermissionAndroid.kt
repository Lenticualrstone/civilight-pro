package app.civilight.pro.weblink

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.io.File

/** Android 17부터 같은 와이파이의 기기와 바로 통신하려면 있어야 한다. 기기에는 「주변 기기」로 보인다. */
private const val LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"

/** 「주변 기기」 권한. 없어도 연결은 되고, 있으면 같은 와이파이로 바로 잇는다. */
@androidx.compose.runtime.Stable
internal class NearbyPermission(private val context: Context, private val activity: Activity?) {
    internal var launcher: ActivityResultLauncher<Array<String>>? = null
    /** 이 기기에 이 권한이 있는지(Android 17부터). 없는 기기는 묻지 않아도 된다. */
    val exists: Boolean = Build.VERSION.SDK_INT >= 37
    var granted by mutableStateOf(read())
        private set
    private var asked by mutableStateOf(mark.exists())
    /** 「연결」을 누르면 권한 창이 뜨는지. */
    val first: Boolean get() = !granted && !asked

    // 백업으로 새 기기에 옮겨지면 거기서는 아직 묻지 않은 것이므로 백업되지 않는 자리에 둔다.
    private val mark: File get() = File(context.noBackupFilesDir, "web-link-asked")

    private fun has(name: String) = context.checkSelfPermission(name) == PackageManager.PERMISSION_GRANTED
    private fun read() = !exists || has(LOCAL_NETWORK)
    fun refresh() { granted = read() }

    /** 처음 연결할 때 한 번만 묻는다. 물었으면 true(답은 [launcher]로), 물을 것이 없으면 false. */
    fun askOnce(): Boolean {
        if (asked) return false
        val want = buildList {
            if (!granted) add(LOCAL_NETWORK)
            if (Build.VERSION.SDK_INT >= 33 && !has(Manifest.permission.POST_NOTIFICATIONS)) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (want.isEmpty()) return false
        return launch(want)
    }

    /** 「켜기」: 창으로 물을 수 있으면 묻고, 더는 창이 뜨지 않으면 이 앱의 설정을 연다. */
    fun turnOn() {
        val askable = !asked || activity?.shouldShowRequestPermissionRationale(LOCAL_NETWORK) == true
        if (askable && launch(listOf(LOCAL_NETWORK))) return
        val page = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        runCatching { context.startActivity(page.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    private fun launch(names: List<String>): Boolean {
        val l = launcher ?: return false
        if (runCatching { l.launch(names.toTypedArray()) }.isFailure) return false
        runCatching { mark.createNewFile() }
        asked = true
        return true
    }
}

/** [onAnswer]는 권한 창이 닫힌 뒤(허용이든 거절이든). 설정에서 켜고 돌아와도 바로 따라간다. */
@Composable
internal fun rememberNearby(onAnswer: () -> Unit): NearbyPermission {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val answer by rememberUpdatedState(onAnswer)
    val nearby = remember(context, activity) { NearbyPermission(context.applicationContext, activity) }
    nearby.launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { nearby.refresh(); answer() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { nearby.refresh() }
    return nearby
}
