package app.civilight.pro.weblink

import android.content.Context
import android.util.Log
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate.InstallState
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

/**
 * 구글 코드 스캐너(카메라 권한 없음). 스캐너는 Google Play 서비스가 처음 쓸 때 받아 오는 모듈이라,
 * 없으면 받는 동안을 알리고 다 받으면 바로 연다. 화면이 아니라 앱에 붙어 있어 스캐너가 앞에 있는 동안 화면이 멈춰도 답을 받는다.
 */
internal class PlayScanner(context: Context) : LinkScanner {
    private val app = context.applicationContext
    private val scanner by lazy {
        GmsBarcodeScanning.getClient(app, GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).enableAutoZoom().build())
    }
    private val modules by lazy { ModuleInstall.getClient(app) }
    /** 이번 스캔의 번호. [stop]하거나 새로 스캔하면 앞의 답은 버린다. */
    private var turn = 0
    private var listener: InstallStatusListener? = null

    override fun scan(onResult: (ScanResult) -> Unit) {
        stop()
        val mine = turn
        val tell = { r: ScanResult -> if (mine == turn) onResult(r) }
        runCatching {
            modules.areModulesAvailable(scanner)
                .addOnSuccessListener { if (mine == turn) { if (it.areModulesAvailable()) open(tell) else fetch(mine, tell) } }
                // 모듈을 묻지 못해도 스캐너는 열릴 수 있다. 열어 보고 그 답을 따른다.
                .addOnFailureListener { if (mine == turn) open(tell) }
        }.onFailure { tell(ScanResult.None(NoScannerWhy.NoPlay)) }
    }

    override fun stop() {
        turn++
        listener?.let { runCatching { modules.unregisterListener(it) } }
        listener = null
    }

    private fun open(tell: (ScanResult) -> Unit) {
        runCatching {
            scanner.startScan()
                .addOnSuccessListener { tell(ScanResult.Code(it.rawValue.orEmpty())) }
                .addOnCanceledListener { tell(ScanResult.Closed) }
                .addOnFailureListener { e ->
                    // 닫음과 진짜 오류가 같은 코드로 오기도 해서, 까닭을 찾을 때 볼 것을 남긴다.
                    Log.i("CivLink", "스캐너의 답: ${(e as? MlKitException)?.errorCode} ${e.message}")
                    answer(e)?.let(tell)
                }
        }.onFailure { tell(ScanResult.None(NoScannerWhy.NoPlay)) }
    }

    private fun answer(e: Exception): ScanResult? = when ((e as? MlKitException)?.errorCode) {
        // 시스템의 뒤로 가기로 닫으면 스캐너가 답 없이 끝나고, 라이브러리는 그것을 「취소」가 아니라 INTERNAL로 알린다.
        MlKitException.CODE_SCANNER_CANCELLED, MlKitException.INTERNAL -> ScanResult.Closed
        // 스캐너가 이미 떠 있다. 그쪽이 답한다.
        MlKitException.CODE_SCANNER_TASK_IN_PROGRESS -> null
        MlKitException.CODE_SCANNER_GOOGLE_PLAY_SERVICES_VERSION_TOO_OLD, null -> ScanResult.None(NoScannerWhy.NoPlay)
        MlKitException.CODE_SCANNER_UNAVAILABLE, MlKitException.UNAVAILABLE, MlKitException.NETWORK_ISSUE, MlKitException.NOT_ENOUGH_SPACE -> ScanResult.None(NoScannerWhy.NotFetched)
        else -> ScanResult.None(NoScannerWhy.Other)
    }

    private fun fetch(mine: Int, tell: (ScanResult) -> Unit) {
        tell(ScanResult.Fetching)
        val watch = InstallStatusListener { u ->
            if (mine != turn) return@InstallStatusListener
            when (u.installState) {
                InstallState.STATE_COMPLETED -> { quiet(); open(tell) }
                InstallState.STATE_FAILED, InstallState.STATE_CANCELED -> { quiet(); tell(ScanResult.None(NoScannerWhy.NotFetched)) }
            }
        }
        listener = watch
        modules.installModules(ModuleInstallRequest.Builder().addApi(scanner).setListener(watch).build())
            .addOnSuccessListener { if (mine == turn && it.areModulesAlreadyInstalled()) { quiet(); open(tell) } }
            .addOnFailureListener { if (mine == turn) { quiet(); tell(ScanResult.None(NoScannerWhy.NotFetched)) } }
    }

    private fun quiet() {
        listener?.let { runCatching { modules.unregisterListener(it) } }
        listener = null
    }
}
