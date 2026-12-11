package com.kgyms.app.ui.member.qr

import com.kgyms.app.ui.member.MemberButton as Button
import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import com.kgyms.app.viewmodel.qr.CheckInAccess
import com.kgyms.app.ui.member.isMemberLightTheme
import com.kgyms.app.ui.member.DashboardDarkPalette
import com.kgyms.app.ui.member.MemberDarkSuccess
import com.kgyms.app.ui.member.FitnessTone
import com.kgyms.app.ui.member.LocalMemberDesign
import com.kgyms.app.ui.member.MemberCardShape
import com.kgyms.app.ui.member.memberDesign
import com.kgyms.app.ui.member.PreserveMemberServiceAppearance
import com.kgyms.app.ui.member.memberAccentBrush
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.graphics.Brush
import com.kgyms.app.R
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import com.kgyms.app.data.model.SpecialPackages
import com.kgyms.app.ui.member.profile.LocalProfilePalette
import com.kgyms.app.ui.member.profile.profileText as tr
import com.kgyms.app.viewmodel.qr.CheckInOutcome
import com.kgyms.app.viewmodel.qr.QrCheckInPhase
import com.kgyms.app.viewmodel.qr.QrCheckInResultUi
import com.kgyms.app.viewmodel.qr.QrCheckInViewModel
import com.kgyms.app.viewmodel.qr.QrPackageUi
import com.kgyms.app.viewmodel.qr.QrPaymentDetailUi
import com.kgyms.app.viewmodel.qr.QrPaymentMessage
import com.kgyms.app.viewmodel.qr.QrPaymentUiState
import com.kgyms.app.viewmodel.qr.QrPaymentViewModel

private enum class QrPage { Hub, CheckIn, Payment }

/**
 * Tab QR của hội viên: hai ô chia đôi, "Điểm danh" (quét mã ở quầy) và "Thanh toán gói tập" (tạo mã VietQR).
 */
@Composable
internal fun MemberQrScreen(
    onHome: () -> Unit,
    openPackageId: String? = null,
    onPackageOpened: () -> Unit = {},
    openTicketId: String? = null,
    onTicketOpened: () -> Unit = {},
) {
    var pageName by rememberSaveable { mutableStateOf(QrPage.Hub.name) }
    /** Gói cần mở sẵn khi vào màn thanh toán (vd vé ngày). */
    var preselect by rememberSaveable { mutableStateOf<String?>(null) }
    val page = QrPage.valueOf(pageName)
    var ticket by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(openTicketId) {
        if (openTicketId != null) {
            ticket = openTicketId
            pageName = QrPage.Payment.name
            onTicketOpened()
        }
    }
    // Đến từ "Đăng ký" ở danh mục gói: vào thẳng thanh toán với gói đó.
    LaunchedEffect(openPackageId) {
        if (openPackageId != null) {
            preselect = openPackageId
            pageName = QrPage.Payment.name
            onPackageOpened()
        }
    }
    // Đăng ký trước nên các BackHandler sâu hơn (màn VietQR) được ưu tiên.
    BackHandler(enabled = page != QrPage.Hub) { pageName = QrPage.Hub.name }

    when (page) {
        QrPage.Hub -> QrHub(
            onCheckIn = { pageName = QrPage.CheckIn.name },
            onPayment = { preselect = null; pageName = QrPage.Payment.name },
            onHome = onHome
        )
        QrPage.CheckIn -> QrCheckInScreen(
            onBack = { pageName = QrPage.Hub.name },
            onBuyDayPass = { preselect = SpecialPackages.DAY_PASS; pageName = QrPage.Payment.name },
            onViewPackages = { preselect = null; pageName = QrPage.Payment.name }
        )
        QrPage.Payment -> PreserveMemberServiceAppearance {
            QrPaymentScreen(
                preselectPackageId = preselect,
                onPreselectHandled = { preselect = null },
                ticketId = ticket,
                onTicketHandled = { ticket = null },
                onBack = { pageName = QrPage.Hub.name }
            )
        }
    }
}

/* ============================ KHUNG CHUNG ============================ */

@Composable
private fun QrPageScaffold(
    title: String,
    tag: String,
    onBack: () -> Unit,
    backLabel: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState())
            .padding(24.dp).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp).testTag("${tag}_back"),
            contentPadding = PaddingValues(end = 12.dp)) { Text("‹ $backLabel") }
        Text(title, style = MaterialTheme.typography.headlineMedium)
        content()
    }
}

@Composable
private fun QrCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    border: Color? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalProfilePalette.current
    val shape = RoundedCornerShape(22.dp)
    val stroke = BorderStroke(1.dp, border ?: p.border)
    val inner: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = p.card, border = stroke, modifier = modifier.fillMaxWidth()) { inner() }
    } else {
        Surface(shape = shape, color = p.card, border = stroke, modifier = modifier.fillMaxWidth()) { inner() }
    }
}

@Composable
private fun QrPrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, loading: Boolean = false) {
    val p = LocalProfilePalette.current
    val dark = p === DashboardDarkPalette
    val design = LocalMemberDesign.current
    val buttonContent = design?.onPrimary ?: if (dark) MaterialTheme.colorScheme.onPrimary else Color.White
    Button(
        onClick = onClick, enabled = enabled && !loading,
        colors = ButtonDefaults.buttonColors(containerColor = p.accent, contentColor = buttonContent),
        shape = RoundedCornerShape(18.dp), modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        if (loading) CircularProgressIndicator(Modifier.size(20.dp),
            color = design?.onPrimary ?: if (dark) p.muted else Color.White, strokeWidth = 2.dp)
        else Text(text)
    }
}

/** Toast một lần cho thông báo của ViewModel. */
@Composable
private fun QrToast(text: String?, onShown: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(text) {
        if (text != null) {
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
            onShown()
        }
    }
}

/* ============================ HUB ============================ */

@Composable
private fun QrHub(onCheckIn: () -> Unit, onPayment: () -> Unit, onHome: () -> Unit) {
    val p = LocalProfilePalette.current
    QrPageScaffold(tr("Dịch vụ QR", "QR services"), "member_screen_qr", onHome, tr("Trang chủ", "Home")) {
        Text(tr("Bạn muốn làm gì?", "What would you like to do?"), color = p.muted)
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            QrTile(
                icon = R.drawable.qr_icon_scan,
                title = tr("Điểm danh", "Check in"),
                detail = tr("Quét mã ở quầy để vào hoặc ra", "Scan the desk code to enter or leave"),
                action = tr("Mở camera", "Open camera"),
                tone = memberDesign().activity,
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("qr_checkin"),
                onClick = onCheckIn
            )
            QrTile(
                icon = R.drawable.qr_icon_pay,
                title = tr("Thanh toán gói tập", "Pay for a package"),
                detail = tr("Chọn gói rồi chuyển khoản bằng VietQR", "Pick a package and pay by VietQR"),
                action = tr("Chọn gói", "Choose"),
                tone = FitnessTone(p.accent, p.tint, p.accent),
                modifier = Modifier.weight(1f).fillMaxHeight().testTag("qr_payment"),
                onClick = onPayment
            )
        }
    }
}

/** Một nửa của màn chọn: biểu tượng lớn, tên, mô tả và nút gợi ý hành động. */
@Composable
private fun QrTile(
    icon: Int,
    title: String,
    detail: String,
    action: String,
    tone: FitnessTone,
    modifier: Modifier,
    onClick: () -> Unit
) {
    val p = LocalProfilePalette.current
    Surface(onClick = onClick, modifier = modifier.heightIn(min = 280.dp), shape = MemberCardShape,
        color = p.card, border = BorderStroke(1.dp, p.border)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(88.dp).background(tone.surface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(painterResource(icon), null, Modifier.size(44.dp), tint = tone.ink)
            }
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            Text(detail, color = p.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            Text("$action ›", color = tone.ink, fontWeight = FontWeight.SemiBold)
        }
    }
}

/* ============================ ĐIỂM DANH ============================ */

@Composable
private fun QrCheckInScreen(
    onBack: () -> Unit,
    onBuyDayPass: () -> Unit,
    onViewPackages: () -> Unit,
    viewModel: QrCheckInViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()
    val access by viewModel.access.collectAsState()
    val context = LocalContext.current
    val p = LocalProfilePalette.current

    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var askedOnce by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
    }
    LaunchedEffect(Unit) { viewModel.scanAgain() }
    // Chỉ xin quyền camera khi tài khoản được phép quét.
    LaunchedEffect(access) {
        if (access == CheckInAccess.Allowed && !hasPermission && !askedOnce) {
            askedOnce = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    QrPageScaffold(tr("Điểm danh", "Check-in"), "qr_checkin_screen", onBack, tr("Quay lại", "Back")) {
        // Đã có kết quả thì giữ kết quả, kể cả khi gói vừa đổi.
        if (access != CheckInAccess.Allowed && state.phase == QrCheckInPhase.Scanning) {
            if (access == CheckInAccess.Checking) {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
            } else QrCard(Modifier.testTag("qr_checkin_locked"), border = p.accent) {
                Text(tr("Bạn chưa đăng ký gói tập", "You don't have a package yet"), style = MaterialTheme.typography.titleMedium)
                Text(tr("Cần một gói tập còn hạn hôm nay để quét mã điểm danh.", "You need a package valid today to scan the check-in code."), color = p.muted)
                QrPrimaryButton(tr("Xem gói tập", "View packages"), onViewPackages)
                OutlinedButton(onClick = onBuyDayPass, modifier = Modifier.fillMaxWidth()) { Text(tr("Mua vé ngày", "Buy day pass")) }
            }
            return@QrPageScaffold
        }

        if (!hasPermission) {
            QrCard {
                Text(tr("Cần quyền camera", "Camera permission needed"), style = MaterialTheme.typography.titleMedium)
                Text(tr("KgyMs dùng camera để quét mã QR điểm danh ở quầy. Ảnh không được lưu hay gửi đi.",
                    "KgyMs uses the camera only to scan the check-in QR at the desk. No images are saved or sent."), color = p.muted)
                QrPrimaryButton(tr("Cấp quyền camera", "Allow camera"), { permissionLauncher.launch(Manifest.permission.CAMERA) })
                TextButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                }) { Text(tr("Mở cài đặt ứng dụng", "Open app settings")) }
            }
            return@QrPageScaffold
        }

        if (state.showCamera) {
            Box(
                Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp)).background(Color.Black)
                    .testTag("qr_camera"),
                contentAlignment = Alignment.Center
            ) {
                QrCameraPreview(onCode = viewModel::onCodeScanned, modifier = Modifier.fillMaxSize())
                ScanFrame(p.accent, Modifier.fillMaxSize(0.68f))
                if (state.phase == QrCheckInPhase.Processing) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            Text(
                if (state.phase == QrCheckInPhase.Processing) tr("Đang xử lý…", "Processing…")
                else tr("Đưa mã QR vào trong khung, app tự quét.", "Fit the QR inside the frame; it scans automatically."),
                fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()
            )
            if (state.phase != QrCheckInPhase.Processing) QrCard {
                QrStep(1, tr("Đến quầy lễ tân, tìm mã QR trên màn hình.", "Find the QR code on the front-desk screen."))
                QrStep(2, tr("Hướng camera vào mã. Mã đổi mỗi 30 giây.", "Point your camera at it. It changes every 30 seconds."))
                QrStep(3, tr("Khi ra về, quét lại để check-out.", "Scan again when you leave to check out."))
            }
        }

        when (val phase = state.phase) {
            is QrCheckInPhase.Done -> CheckInResultCard(phase.result, onScanAgain = viewModel::scanAgain, onBuyDayPass = onBuyDayPass)
            is QrCheckInPhase.Failed -> QrCard(border = p.danger) {
                Text(tr("Không điểm danh được", "Check-in failed"), style = MaterialTheme.typography.titleMedium, color = p.danger)
                Text(phase.message, color = p.muted)
                QrPrimaryButton(tr("Quét lại", "Scan again"), viewModel::scanAgain)
            }
            else -> Unit
        }
    }
}

/** Bốn góc khung ngắm vẽ đè lên camera. */
@Composable
private fun ScanFrame(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val length = size.minDimension * 0.18f
        val stroke = 5.dp.toPx()
        listOf(Offset(0f, 0f), Offset(size.width, 0f), Offset(0f, size.height), Offset(size.width, size.height)).forEach { corner ->
            val x = if (corner.x == 0f) length else -length
            val y = if (corner.y == 0f) length else -length
            drawLine(color, corner, corner + Offset(x, 0f), stroke, StrokeCap.Round)
            drawLine(color, corner, corner + Offset(0f, y), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun QrStep(number: Int, text: String) {
    val p = LocalProfilePalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(28.dp).background(p.tint, CircleShape), contentAlignment = Alignment.Center) {
            Text("$number", color = p.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        }
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun CheckInResultCard(result: QrCheckInResultUi, onScanAgain: () -> Unit, onBuyDayPass: () -> Unit) {
    val p = LocalProfilePalette.current
    val (title, detail) = when (result.outcome) {
        CheckInOutcome.CheckedIn -> tr("Check-in thành công", "Checked in") to buildString {
            append(tr("Vào lúc ", "At ")); append(result.time)
            if (result.packageName.isNotBlank()) append(" • ").append(result.packageName)
            append(". ").append(tr("Quét lại khi ra về để check-out.", "Scan again when leaving to check out."))
        }
        CheckInOutcome.CheckedOut -> tr("Check-out thành công", "Checked out") to
            tr("Vào ${result.since} • Ra ${result.time} • ${result.minutes} phút tập.",
                "In ${result.since} • Out ${result.time} • ${result.minutes} min workout.")
        CheckInOutcome.NotCheckInCode -> tr("Không phải mã điểm danh", "Not a check-in code") to
            tr("Hãy quét mã QR trên màn hình ở quầy KgyMs.", "Scan the QR shown on the KgyMs front-desk screen.")
        CheckInOutcome.InvalidCode -> tr("Mã đã hết hạn", "Code expired") to
            tr("Mã đổi mỗi 30 giây. Hãy quét mã mới trên màn hình ở quầy.", "The code changes every 30 seconds. Scan the current one at the desk.")
        CheckInOutcome.StaffNotRequired -> tr("Không cần điểm danh", "No check-in needed") to
            tr("Tài khoản admin và PT không cần điểm danh.", "Admin and trainer accounts don't need to check in.")
        CheckInOutcome.NoActiveMembership -> tr("Bạn chưa đăng ký gói tập", "You don't have a package yet") to
            tr("Bạn cần gói tập còn hạn hôm nay để vào phòng gym. Có thể mua vé ngày.",
                "You need a membership valid today. You can buy a day pass.")
    }
    val design = memberDesign()
    val (ink, border) = when (result.outcome) {
        CheckInOutcome.CheckedIn, CheckInOutcome.CheckedOut -> design.success.ink to design.success.fill
        CheckInOutcome.NotCheckInCode, CheckInOutcome.InvalidCode -> p.danger to p.border
        CheckInOutcome.NoActiveMembership -> design.energy.ink to p.border
        CheckInOutcome.StaffNotRequired -> p.text to p.border
    }
    QrCard(border = border) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold,
            color = ink, modifier = Modifier.testTag("qr_checkin_result"))
        Text(detail, color = p.muted)
        if (result.outcome == CheckInOutcome.NoActiveMembership) {
            QrPrimaryButton(tr("Mua vé ngày", "Buy day pass"), onBuyDayPass)
        }
        if (result.isSuccess) {
            OutlinedButton(onClick = onScanAgain, modifier = Modifier.fillMaxWidth()) { Text(tr("Quét mã khác", "Scan another")) }
        } else {
            OutlinedButton(onClick = onScanAgain, modifier = Modifier.fillMaxWidth()) { Text(tr("Quét lại", "Scan again")) }
        }
    }
}

/* ============================ THANH TOÁN ============================ */

@Composable
private fun QrPaymentScreen(
    preselectPackageId: String?,
    onPreselectHandled: () -> Unit,
    ticketId: String?,
    onTicketHandled: () -> Unit,
    onBack: () -> Unit,
    viewModel: QrPaymentViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    LaunchedEffect(ticketId) {
        if (ticketId != null) {
            viewModel.openTicket(ticketId)
            onTicketHandled()
        }
    }

    LaunchedEffect(preselectPackageId) {
        if (preselectPackageId != null) {
            viewModel.preselectPackage(preselectPackageId)
            onPreselectHandled()
        }
    }

    QrToast(state.error, viewModel::onErrorShown)
    QrToast(
        when (state.message) {
            QrPaymentMessage.Cancelled -> tr("Đã huỷ hoá đơn.", "Invoice cancelled.")
            QrPaymentMessage.NotLoggedIn -> tr("Bạn cần đăng nhập để thanh toán.", "Please sign in to pay.")
            QrPaymentMessage.NotReceivedYet -> tr("Chưa nhận được tiền. Vui lòng chờ thêm một chút.",
                "Payment not received yet. Please wait a moment.")
            null -> null
        },
        viewModel::onMessageShown
    )

    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    val detail = state.detail
    if (detail != null) {
        BackHandler { viewModel.closePayment() }
        PaymentDetail(
            detail = detail,
            confirmCancel = state.confirmCancel,
            isCancelling = state.isCancelling,
            onRequestCancel = viewModel::requestCancel,
            onDismissCancel = viewModel::dismissCancel,
            onConfirmCancel = viewModel::confirmCancel,
            onConfirmPayment = viewModel::confirmPayment,
            onClose = viewModel::closePayment
        )
    } else {
        PackageList(state, onDetail = { detailId = it }, onSelect = viewModel::selectPackage,
            onOpenPending = viewModel::openPayment, onBack = onBack)
    }

    state.packages.firstOrNull { it.id == detailId }?.takeIf { detail == null }?.let { pkg ->
        PackageDetailDialog(pkg, onDismiss = { detailId = null }) {
            detailId = null
            viewModel.selectPackage(pkg.id)
        }
    }

    state.confirm?.let { pkg ->
        ConfirmPurchaseDialog(pkg, state.isSubmitting, viewModel::dismissConfirm, viewModel::confirmPurchase)
    }
}

@Composable
private fun packageSummary(pkg: QrPackageUi): String = buildList {
    add(if (pkg.isPt) tr("Gói PT", "PT package") else tr("Gói hội viên", "Membership"))
    if (pkg.isPt && pkg.sessions > 0) add(tr("${pkg.sessions} buổi", "${pkg.sessions} sessions"))
    if (pkg.durationDays > 0) add(tr("${pkg.durationDays} ngày", "${pkg.durationDays} days"))
}.joinToString(" • ")

@Composable
private fun PackageList(
    state: QrPaymentUiState,
    onDetail: (String) -> Unit,
    onSelect: (String) -> Unit,
    onOpenPending: (String) -> Unit,
    onBack: () -> Unit
) {
    val p = LocalProfilePalette.current
    QrPageScaffold(tr("Thanh toán gói tập", "Pay for a package"), "qr_payment_screen", onBack, tr("Quay lại", "Back")) {
        Text(tr("Chọn một gói, app sẽ tạo mã VietQR để bạn chuyển khoản.", "Pick a package and we'll create a VietQR code to pay."),
            color = p.muted)

        if (state.isLoading) {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = p.accent) }
            return@QrPageScaffold
        }

        if (state.pending.isNotEmpty()) {
            Text(tr("Hoá đơn chờ thanh toán", "Awaiting payment"), style = MaterialTheme.typography.titleMedium)
            state.pending.forEach { row ->
                QrCard(Modifier.testTag("qr_pending_${row.paymentId}"), onClick = { onOpenPending(row.paymentId) }, border = p.accent) {
                    Text("${row.paymentId} • ${row.amountLabel}", fontWeight = FontWeight.SemiBold)
                    Text(listOf(row.packageName, row.createdAt).filter { it.isNotBlank() }.joinToString(" • "), color = p.muted)
                }
            }
        }

        if (state.packages.isEmpty()) {
            Text(tr("Chưa có gói nào đang bán.", "No packages for sale yet."), color = p.muted)
        }
        val (trainerPackages, memberPackages) = state.packages.partition { it.isPt }
        if (memberPackages.isNotEmpty()) {
            Text(tr("Gói hội viên", "Memberships"), style = MaterialTheme.typography.titleMedium)
            memberPackages.forEach { PackageCard(it, onDetail, onSelect) }
        }
        if (trainerPackages.isNotEmpty()) {
            Text(tr("Gói PT", "Personal training"), style = MaterialTheme.typography.titleMedium)
            trainerPackages.forEach { PackageCard(it, onDetail, onSelect) }
        }
    }
}

/** Màu nhận diện theo loại gói: hội viên theo màu chủ đạo của app, PT một màu khác để dễ phân biệt. */
@Composable
private fun packageColor(isPt: Boolean): Color = when {
    !isPt -> LocalProfilePalette.current.accent
    isMemberLightTheme() -> Color(0xFF6A45C2)
    else -> Color(0xFF5CC8DA)
}

@Composable
private fun packageHeaderBrush(isPt: Boolean): Brush = if (!isPt) memberAccentBrush()
    else Brush.horizontalGradient(
        if (isMemberLightTheme()) listOf(Color(0xFF4A2E9E), Color(0xFF8464D0))
        else listOf(Color(0xFF1C6672), Color(0xFF123F4A))
    )

/** Thẻ nền thường, màu lan nhẹ từ góc. Chạm thẻ xem chi tiết; chạm nút để đi thanh toán. */
@Composable
private fun PackageCard(pkg: QrPackageUi, onDetail: (String) -> Unit, onSelect: (String) -> Unit) {
    val p = LocalProfilePalette.current
    val color = packageColor(pkg.isPt)
    val pending = pkg.pendingPaymentId != null
    Surface(onClick = { onDetail(pkg.id) }, shape = RoundedCornerShape(22.dp), color = p.card,
        border = BorderStroke(1.dp, if (pending) color else p.border),
        modifier = Modifier.fillMaxWidth().testTag("qr_package_${pkg.id}")) {
        Column(
            Modifier.background(Brush.linearGradient(listOf(Color.Transparent, Color.Transparent, color.copy(alpha = 0.18f))))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(pkg.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(packageSummary(pkg), color = p.muted, style = MaterialTheme.typography.bodySmall)
            Text(pkg.priceLabel, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = color)
            if (pending) Text(tr("Đang chờ thanh toán", "Awaiting payment"), color = color,
                style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("Xem chi tiết ›", "Details ›"), Modifier.weight(1f), color = p.muted,
                    style = MaterialTheme.typography.labelLarge)
                OutlinedButton(onClick = { onSelect(pkg.id) }, border = BorderStroke(1.dp, color),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
                    modifier = Modifier.testTag("qr_package_select_${pkg.id}")) {
                    Text(if (pending) tr("Xem mã QR", "View QR") else tr("Chọn gói", "Select"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/* ============================ HỘP THOẠI GÓI TẬP ============================ */

/** Khung chung: đầu hộp phủ màu (tên, giá), thân cuộn được, hàng nút ở đáy. */
@Composable
private fun PackageDialog(
    pkg: QrPackageUi,
    tag: String,
    onDismiss: () -> Unit,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val p = LocalProfilePalette.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(28.dp), color = p.card, contentColor = p.text, modifier = Modifier.testTag(tag)) {
            Column {
                Column(Modifier.fillMaxWidth().background(packageHeaderBrush(pkg.isPt)).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(packageSummary(pkg), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                    Text(pkg.name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(pkg.priceLabel, color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                }
                // Danh sách quyền lợi dài thì cuộn, nút vẫn luôn thấy.
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                Column(Modifier.padding(start = 24.dp, end = 24.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, content = actions)
            }
        }
    }
}

@Composable
private fun PackageDetailDialog(pkg: QrPackageUi, onDismiss: () -> Unit, onSelect: () -> Unit) {
    val p = LocalProfilePalette.current
    val color = packageColor(pkg.isPt)
    PackageDialog(pkg, "qr_package_detail", onDismiss, actions = {
        QrPrimaryButton(if (pkg.pendingPaymentId != null) tr("Xem mã QR", "View QR") else tr("Chọn gói", "Select"), onSelect)
        TextButton(onClick = onDismiss) { Text(tr("Đóng", "Close")) }
    }) {
        if (pkg.description.isNotBlank()) Text(pkg.description, color = p.muted)
        Text(tr("Quyền lợi và tiện ích", "What's included"), style = MaterialTheme.typography.titleMedium)
        if (pkg.benefits.isEmpty()) Text(tr("Chưa có thông tin quyền lợi. Hỏi quầy lễ tân để biết thêm.",
            "No benefit details yet. Ask the front desk."), color = p.muted)
        pkg.benefits.forEach { benefit ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(22.dp).background(color.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
                    Text("✓", color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
                Text(benefit, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ConfirmPurchaseDialog(pkg: QrPackageUi, submitting: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val p = LocalProfilePalette.current
    PackageDialog(pkg, "qr_payment_confirm", onDismiss, actions = {
        QrPrimaryButton(tr("Tạo mã QR", "Create QR"), onConfirm, loading = submitting)
        TextButton(onClick = onDismiss, enabled = !submitting) { Text(tr("Đóng", "Close")) }
    }) {
        Text(tr("Xác nhận mua gói", "Confirm purchase"), style = MaterialTheme.typography.titleMedium)
        QrStep(1, tr("Hệ thống tạo hoá đơn và mã VietQR.", "We create an invoice and a VietQR code."))
        QrStep(2, tr("Bạn chuyển khoản đúng số tiền và nội dung.", "Transfer the exact amount with the given note."))
        QrStep(3, tr("Gói được kích hoạt khi KgyMs nhận được tiền.", "The package activates once KgyMs receives it."))
        Text(tr("Chưa có khoản tiền nào bị trừ ở bước này.", "No money is taken at this step."),
            color = p.muted, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun PaymentDetail(
    detail: QrPaymentDetailUi,
    confirmCancel: Boolean,
    isCancelling: Boolean,
    onRequestCancel: () -> Unit,
    onDismissCancel: () -> Unit,
    onConfirmCancel: () -> Unit,
    onConfirmPayment: () -> Unit,
    onClose: () -> Unit
) {
    val p = LocalProfilePalette.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val copiedText = tr("Đã sao chép", "Copied")
    val copy: (String) -> Unit = { value ->
        scope.launch {
            clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("KgyMs", value)))
            Toast.makeText(context, copiedText, Toast.LENGTH_SHORT).show()
        }
    }

    QrPageScaffold(detail.packageName.ifBlank { tr("Hoá đơn", "Invoice") }, "qr_payment_detail", onClose, tr("Quay lại danh sách", "Back to list")) {
        when {
            detail.showTicket -> PaidTicket(detail, onClose)
            detail.isCancelled -> QrCard {
                Text(tr("Hoá đơn đã huỷ", "Invoice cancelled"), style = MaterialTheme.typography.titleMedium)
                Text("${detail.paymentId} • ${detail.amountLabel}", color = p.muted)
            }
            detail.isExpired -> QrCard(border = p.danger) {
                Text(tr("Hoá đơn đã hết hạn", "Invoice expired"), style = MaterialTheme.typography.titleMedium,
                    color = p.danger, fontWeight = FontWeight.SemiBold, modifier = Modifier.testTag("qr_payment_expired"))
                Text("${detail.paymentId} • ${detail.amountLabel}", color = p.muted)
                Text(tr("Quay lại danh sách và chọn gói để tạo hoá đơn mới. Nếu bạn đã chuyển tiền cho hoá đơn này, KgyMs sẽ kiểm tra và xử lý, vui lòng liên hệ quầy.",
                    "Go back and pick the package again to create a new invoice. If you already paid this one, KgyMs will review it — please contact the front desk."),
                    color = p.muted)
            }
            else -> {
                val paid = detail.isPaid
                val success = successColor()
                // Báo thành công đặt trên cùng để thấy ngay, không phải cuộn.
                if (paid) {
                    QrCard(Modifier.testTag("qr_payment_paid"), border = success) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            CheckBadge(40.dp)
                            Column(Modifier.weight(1f)) {
                                Text(tr("Đã thanh toán thành công", "Payment successful"), style = MaterialTheme.typography.titleMedium,
                                    color = success, fontWeight = FontWeight.Bold)
                                Text(tr("KgyMs đã nhận ${detail.amountLabel}. Bấm xác nhận để xem vé của bạn.",
                                    "KgyMs received ${detail.amountLabel}. Confirm to see your ticket."),
                                    color = p.muted, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }

                Surface(shape = RoundedCornerShape(24.dp), color = Color.White, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Image(painterResource(R.drawable.notification_large_icon), null, Modifier.size(56.dp))
                        Text(detail.amountLabel, color = Color.Black, style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold)
                        Box(contentAlignment = Alignment.Center) {
                            if (detail.qrPayload.isNotBlank()) {
                                // Đã trả thì làm mờ hẳn mã để không ai quét chuyển lần nữa.
                                QrCodeImage(detail.qrPayload, tr("Mã VietQR", "VietQR code"),
                                    Modifier.fillMaxWidth().aspectRatio(1f).alpha(if (paid) 0.08f else 1f).testTag("qr_payment_code"))
                            }
                            if (paid) CheckBadge(112.dp)
                        }
                        Text(detail.accountName, color = Color.Black, fontWeight = FontWeight.SemiBold)
                        Text("${detail.bankName} • ${detail.accountNo}", color = Color.DarkGray)
                    }
                }

                if (!paid) {
                    WaitingCard(detail)
                    Text(tr("Quét bằng app ngân hàng hoặc MoMo. Giữ nguyên số tiền và nội dung chuyển khoản.",
                        "Scan with any banking app or MoMo. Keep the amount and transfer note unchanged."),
                        color = p.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    QrCard {
                        CopyRow(tr("Số tiền", "Amount"), detail.amountLabel, null, copy)
                        CopyRow(tr("Ngân hàng", "Bank"), detail.bankName, null, copy)
                        CopyRow(tr("Số tài khoản", "Account no."), detail.accountNo, detail.accountNo, copy)
                        CopyRow(tr("Chủ tài khoản", "Account name"), detail.accountName, null, copy)
                        CopyRow(tr("Nội dung", "Transfer note"), detail.transferContent, detail.transferContent, copy)
                    }
                }

                QrPrimaryButton(tr("Xác nhận thanh toán", "Confirm payment"), onConfirmPayment,
                    Modifier.testTag("qr_payment_confirm_paid"))

                if (!paid) {
                    OutlinedButton(
                        onClick = onRequestCancel, enabled = !isCancelling,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = p.danger),
                        border = BorderStroke(1.dp, p.danger),
                        modifier = Modifier.fillMaxWidth().testTag("qr_payment_cancel")
                    ) { Text(tr("Huỷ hoá đơn", "Cancel invoice")) }
                }
            }
        }
    }

    if (confirmCancel && detail.isPending) {
        AlertDialog(
            onDismissRequest = onDismissCancel,
            title = { Text(tr("Huỷ hoá đơn ${detail.paymentId}?", "Cancel invoice ${detail.paymentId}?")) },
            text = { Text(tr("Chỉ huỷ khi bạn chưa chuyển khoản. Nếu đã chuyển, hãy chờ KgyMs xác nhận.",
                "Only cancel if you haven't transferred yet. If you have, please wait for KgyMs to confirm.")) },
            confirmButton = {
                TextButton(onClick = onConfirmCancel, enabled = !isCancelling) {
                    Text(if (isCancelling) tr("Đang huỷ…", "Cancelling…") else tr("Huỷ hoá đơn", "Cancel invoice"), color = p.danger)
                }
            },
            dismissButton = { TextButton(onClick = onDismissCancel, enabled = !isCancelling) { Text(tr("Giữ lại", "Keep")) } }
        )
    }
}

@Composable
private fun successColor(): Color = when {
    LocalProfilePalette.current === DashboardDarkPalette -> MemberDarkSuccess
    isMemberLightTheme() -> Color(0xFF1B7F4B)
    else -> Color(0xFF4CD28A)
}

@Composable
private fun CheckBadge(size: Dp) {
    val color = successColor()
    val palette = LocalProfilePalette.current
    val mark = if (palette === DashboardDarkPalette) palette.background else Color.White
    Canvas(Modifier.size(size)) {
        val s = this.size.minDimension
        drawCircle(color)
        val stroke = s * 0.09f
        drawLine(mark, Offset(s * 0.28f, s * 0.52f), Offset(s * 0.44f, s * 0.68f), stroke, StrokeCap.Round)
        drawLine(mark, Offset(s * 0.44f, s * 0.68f), Offset(s * 0.73f, s * 0.36f), stroke, StrokeCap.Round)
    }
}

/** Trạng thái đang chờ tiền, kèm đồng hồ đếm ngược tới hạn chuyển khoản. */
@Composable
private fun WaitingCard(detail: QrPaymentDetailUi) {
    val p = LocalProfilePalette.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(detail.expiresAt) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    QrCard(border = p.accent) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(22.dp), color = p.accent, strokeWidth = 2.dp)
            Text(tr("Đang chờ nhận tiền", "Waiting for your transfer"), Modifier.weight(1f),
                fontWeight = FontWeight.SemiBold, color = p.accent)
            val left = ((detail.expiresAt - now) / 1000).coerceAtLeast(0)
            if (detail.expiresAt > 0) {
                Text("%02d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold)
            }
        }
        if (detail.expiresAtLabel.isNotBlank()) {
            Text(tr("Vui lòng chuyển khoản trước ${detail.expiresAtLabel}.", "Please transfer before ${detail.expiresAtLabel}."),
                style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("qr_payment_expires"))
        }
        Text(tr("Khi KgyMs nhận được tiền, màn này sẽ báo thành công. Sau đó bạn bấm \"Xác nhận thanh toán\".",
            "Once KgyMs receives the money, this screen shows success. Then tap \"Confirm payment\"."),
            color = p.muted, style = MaterialTheme.typography.bodySmall)
    }
}

/** Vé đã thanh toán. */
@Composable
private fun PaidTicket(detail: QrPaymentDetailUi, onDone: () -> Unit) {
    val p = LocalProfilePalette.current
    Surface(shape = RoundedCornerShape(24.dp), color = p.card, border = BorderStroke(1.dp, successColor()),
        modifier = Modifier.fillMaxWidth().testTag("qr_payment_ticket")) {
        Column {
            Column(Modifier.fillMaxWidth().background(memberAccentBrush()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(80.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.notification_large_icon), null, Modifier.size(76.dp))
                }
                Text(tr("Vé đã thanh toán", "Paid ticket"), color = Color.White, style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold)
                Text(detail.amountLabel, color = Color.White, style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold)
            }
            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckBadge(22.dp)
                    Text(tr("Gói đã được kích hoạt", "Package activated"), color = successColor(), fontWeight = FontWeight.SemiBold)
                }
                HorizontalDivider(color = p.border)
                TicketRow(tr("Gói tập", "Package"), detail.packageName)
                TicketRow(tr("Mã hoá đơn", "Invoice"), detail.paymentId)
                TicketRow(tr("Xác nhận lúc", "Confirmed at"), detail.paidAt)
                TicketRow(tr("Thời hạn", "Valid"), detail.period)
            }
        }
    }
    QrPrimaryButton(tr("Hoàn tất", "Done"), onDone, Modifier.testTag("qr_payment_done"))
}

@Composable
private fun TicketRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, color = LocalProfilePalette.current.muted)
        Text(value, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End)
    }
}

@Composable
private fun CopyRow(label: String, value: String, copyValue: String?, onCopy: (String) -> Unit) {
    val p = LocalProfilePalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, color = p.muted, style = MaterialTheme.typography.labelMedium)
            Text(value, fontWeight = FontWeight.SemiBold)
        }
        if (copyValue != null) {
            TextButton(onClick = { onCopy(copyValue) }) { Text(tr("Sao chép", "Copy")) }
        }
    }
}
