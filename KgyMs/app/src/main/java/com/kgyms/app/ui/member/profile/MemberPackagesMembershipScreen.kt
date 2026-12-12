package com.kgyms.app.ui.member.profile

import com.kgyms.app.ui.member.isMemberLightTheme
import com.kgyms.app.ui.member.MemberPinkGradient
import com.kgyms.app.ui.member.MemberButton as Button
import com.kgyms.app.viewmodel.membership.elapsedFraction
import com.kgyms.app.viewmodel.membership.daysLeft
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.draw.clip
import com.kgyms.app.ui.member.memberAccentBrush
import com.kgyms.app.ui.member.memberPtBrush
import com.kgyms.app.ui.member.memberPtColor
import com.kgyms.app.ui.member.LocalMemberDesign
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.tooling.preview.Preview
import com.kgyms.app.data.model.GymPackage
import com.kgyms.app.data.model.MembershipStatus
import com.kgyms.app.data.model.PackageType
import com.kgyms.app.viewmodel.membership.*
import java.text.NumberFormat
import java.util.Locale
import com.kgyms.app.ui.member.MemberOutlinedButton as OutlinedButton
import com.kgyms.app.ui.member.MemberTextButton as TextButton

/** onCheckout is a handoff only. The default route has no purchase or payment operation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MemberPackagesMembershipScreen(
    state: MembershipUiState,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onCheckout: ((uid: String, pkg: GymPackage) -> Unit)? = null,
    openCatalog: Boolean = false,
    ownedOnly: Boolean = false,
    /** Mở sẵn bộ lọc "Có PT" (vd từ màn đặt lịch). */
    openTrainerOnly: Boolean = false,
) {
    var tab by rememberSaveable(state.uid, openCatalog) { mutableIntStateOf(if (openCatalog) 1 else 0) }
    var packageId by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    var membershipId by rememberSaveable(state.uid) { mutableStateOf<String?>(null) }
    val p = LocalProfilePalette.current
    var filter by rememberSaveable(state.uid, openTrainerOnly) {
        mutableStateOf(if (openTrainerOnly) CatalogFilter.Trainer else CatalogFilter.All)
    }
    val owned = state.owned
    Scaffold(containerColor = p.background, contentColor = p.text) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(8.dp)) {
                TextButton(onClick = onBack, modifier = Modifier.testTag("packages_back")) {
                    Text(profileText("‹ Quay lại", "‹ Back"))
                }
            }
            Text(if (ownedOnly) profileText("Thẻ hội viên", "Membership cards") else profileText("Gói tập & hội viên", "Packages & Membership"),
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (!ownedOnly) PrimaryTabRow(selectedTabIndex = tab, containerColor = p.background, contentColor = p.accent) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, modifier = Modifier.testTag("packages_tab_owned"),
                    text = { Text(profileText("Gói của tôi", "My memberships")) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, modifier = Modifier.testTag("packages_tab_catalog"),
                    text = { Text(profileText("Khám phá gói", "Explore packages")) })
            }
            LazyColumn(Modifier.fillMaxSize().testTag("packages_list"),
                contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (state.uid == null) {
                    item { Text(profileText("Vui lòng đăng nhập để xem gói tập và hội viên.", "Sign in to view packages and memberships.")) }
                } else if (ownedOnly || tab == 0) {
                    item { Text(membershipSummaryText(state), style = MaterialTheme.typography.bodyMedium) }
                    if (state.packagesError != null) item { LoadError(state.packagesError, onRetry) }
                    when {
                        state.membershipsLoading -> item { LoadingPackages() }
                        state.membershipsError != null -> item { LoadError(state.membershipsError, onRetry) }
                        owned.isEmpty() -> item { Text(profileText("Bạn chưa đăng ký gói tập nào.", "You have no memberships yet."), Modifier.testTag("memberships_empty")) }
                        else -> items(owned, key = { it.membership.id }) { row ->
                            MembershipPassCard(row, state, tag = "membership_${row.membership.id}") { membershipId = row.membership.id }
                        }
                    }
                } else {
                    val shown = state.catalog.filter { filter.matches(it) }
                    if (!state.packagesLoading && state.packagesError == null && state.catalog.isNotEmpty()) {
                        item(key = "catalog_filters") { CatalogFilters(state.catalog, filter) { filter = it } }
                    }
                    when {
                        state.packagesLoading -> item { LoadingPackages() }
                        state.packagesError != null -> item { LoadError(state.packagesError, onRetry) }
                        state.catalog.isEmpty() -> item { Text(profileText("Hiện chưa có gói đang bán.", "No packages are currently on sale."), Modifier.testTag("packages_empty")) }
                        shown.isEmpty() -> item {
                            Text(if (filter == CatalogFilter.Trainer) profileText("Hiện chưa có gói nào kèm PT.", "No packages with a trainer yet.")
                            else profileText("Không có gói trong mục này.", "No packages here."), color = p.muted)
                        }
                        else -> items(shown, key = { it.id }) { pkg ->
                            CatalogCard(pkg, state.trainerNames[pkg.trainerUid], onDetails = { packageId = pkg.id },
                                onRegister = onCheckout?.let { checkout -> { checkout(state.uid, pkg) } })
                        }
                    }
                }
            }
        }
    }
    val selectedMembership = owned.firstOrNull { it.membership.id == membershipId }
    val selectedPackage = state.catalog.firstOrNull { !ownedOnly && it.id == packageId }
    if (state.uid != null && (selectedMembership != null || selectedPackage != null)) {
        ModalBottomSheet(onDismissRequest = { packageId = null; membershipId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = p.card, contentColor = p.text) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp).navigationBarsPadding(),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (selectedMembership != null) {
                    OwnedContent(selectedMembership, state, details = true)
                } else if (selectedPackage != null) {
                    PackageHeader(selectedPackage, Modifier.clip(RoundedCornerShape(20.dp)))
                    PackageFacts(selectedPackage, state.trainerNames[selectedPackage.trainerUid])
                    PackageDescription(selectedPackage)
                    Text(profileText("Bước tiếp theo là thanh toán bằng mã VietQR.", "Next you'll pay with a VietQR code."),
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                    Button(
                        enabled = onCheckout != null,
                        onClick = { onCheckout?.invoke(state.uid, selectedPackage) },
                        modifier = Modifier.fillMaxWidth().testTag("package_checkout"),
                    ) { Text(if (onCheckout == null) profileText("Đăng ký — chưa tích hợp", "Register — not integrated") else profileText("Đăng ký và thanh toán", "Register and pay")) }
                }
                TextButton(onClick = { packageId = null; membershipId = null }, Modifier.fillMaxWidth().testTag("package_detail_close")) {
                    Text(profileText("Đóng", "Close"))
                }
            }
        }
    }
}

private enum class CatalogFilter {
    All, Member, Trainer;

    fun matches(pkg: GymPackage): Boolean = when (this) {
        All -> true
        Member -> pkg.type != PackageType.PT
        Trainer -> pkg.type == PackageType.PT
    }
}

@Composable
private fun CatalogFilters(catalog: List<GymPackage>, selected: CatalogFilter, onSelect: (CatalogFilter) -> Unit) {
    val p = LocalProfilePalette.current
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CatalogFilter.entries.forEach { filter ->
            val label = when (filter) {
                CatalogFilter.All -> profileText("Tất cả", "All")
                CatalogFilter.Member -> profileText("Hội viên", "Membership")
                CatalogFilter.Trainer -> profileText("Có PT", "With trainer")
            }
            val active = filter == selected
            FilterChip(
                selected = active, onClick = { onSelect(filter) },
                label = { Text("$label (${catalog.count { filter.matches(it) }})") },
                shape = RoundedCornerShape(50), modifier = Modifier.testTag("packages_filter_${filter.name.lowercase()}"),
                colors = FilterChipDefaults.filterChipColors(labelColor = p.muted, selectedContainerColor = p.tint,
                    selectedLabelColor = p.accent),
            )
        }
    }
}

/** Màu theo loại gói, giống màn thanh toán QR: hội viên màu chủ đạo, PT màu khác để phân biệt ngay. */
@Composable
internal fun packageTypeColor(isPt: Boolean): Color = when {
    !isPt -> LocalProfilePalette.current.accent
    memberPtColor() != null -> memberPtColor()!!
    isMemberLightTheme() -> Color(0xFF6A45C2)
    else -> Color(0xFF5CC8DA)
}

@Composable
private fun priceText(pkg: GymPackage): String =
    NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(pkg.price) + "đ"

/** Dải màu đầu thẻ: nhãn loại gói và tên gói. */
@Composable
private fun PackageHeader(pkg: GymPackage, modifier: Modifier = Modifier) =
    PackageBand(pkg.name, pkg.type == PackageType.PT, modifier)

/** Dải màu đầu thẻ gói, dùng chung cho Member và Admin. */
@Composable
internal fun PackageBand(name: String, isPt: Boolean, modifier: Modifier = Modifier) {
    val brush = if (!isPt) memberAccentBrush() else memberPtBrush() ?: Brush.horizontalGradient(
        if (isMemberLightTheme()) listOf(Color(0xFF4A2E9E), Color(0xFF8464D0))
        else listOf(Color(0xFF1C6672), Color(0xFF123F4A))
    )
    Column(modifier.fillMaxWidth().background(brush).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f), contentColor = Color.White) {
            Text(if (isPt) profileText("CÓ PT", "WITH TRAINER") else profileText("HỘI VIÊN", "MEMBERSHIP"),
                Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Text(name, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun PackageFacts(pkg: GymPackage, trainerName: String?) {
    val p = LocalProfilePalette.current
    val isPt = pkg.type == PackageType.PT
    Text(priceText(pkg), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, color = packageTypeColor(isPt))
    val duration = profileText("${pkg.durationDays} ngày", "${pkg.durationDays} days")
    val sessions = profileText("${pkg.sessions} buổi PT", "${pkg.sessions} PT sessions")
    Text(if (isPt && pkg.sessions > 0) "$duration • $sessions" else duration, color = p.muted)
    if (isPt) TrainerText(pkg.trainerUid, trainerName)
}

/** Thẻ gói đang bán. Chạm thẻ hoặc "Chi tiết" để xem đủ quyền lợi. */
@Composable
private fun CatalogCard(pkg: GymPackage, trainerName: String?, onDetails: () -> Unit, onRegister: (() -> Unit)?) {
    val p = LocalProfilePalette.current
    val color = packageTypeColor(pkg.type == PackageType.PT)
    Surface(onClick = onDetails, modifier = Modifier.fillMaxWidth().testTag("catalog_${pkg.id}"), color = p.card,
        contentColor = p.text, shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, p.border)) {
        Column {
            PackageHeader(pkg)
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PackageFacts(pkg, trainerName)
                pkg.benefits.take(3).forEach { benefit ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("✓", color = color, fontWeight = FontWeight.Bold)
                        Text(benefit, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (pkg.benefits.size > 3) {
                    Text(profileText("+${pkg.benefits.size - 3} quyền lợi khác", "+${pkg.benefits.size - 3} more"),
                        color = p.muted, style = MaterialTheme.typography.bodySmall)
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onDetails, modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        border = BorderStroke(1.dp, color), colors = ButtonDefaults.outlinedButtonColors(contentColor = color)) {
                        Text(profileText("Chi tiết", "Details"))
                    }
                    if (onRegister != null) {
                        Button(onClick = onRegister, modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag("catalog_register_${pkg.id}")) { Text(profileText("Đăng ký", "Register")) }
                    }
                }
            }
        }
    }
}

/** Thẻ hội viên: nhìn là biết gói gì, còn bao lâu, còn mấy buổi PT. */
@Composable
private fun MembershipPassCard(row: OwnedMembershipUi, state: MembershipUiState, tag: String, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    // Gói còn giá trị thì thẻ tô màu; gói đã hết/hủy thì thẻ xám để phân biệt ngay.
    val live = row.validity in listOf(MembershipValidity.Active, MembershipValidity.NotStarted, MembershipValidity.Pending, MembershipValidity.Frozen)
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag(tag), color = p.card,
        contentColor = if (live) Color.White else p.text, shape = RoundedCornerShape(20.dp),
        border = if (live) null else BorderStroke(1.dp, p.border)) {
        Column(
            Modifier.background(if (live && LocalMemberDesign.current != null) memberAccentBrush() else Brush.linearGradient(if (live) if (isMemberLightTheme()) MemberPinkGradient else listOf(Color(0xFF7B2FF7), Color(0xFF2B1B6B)) else listOf(p.card, p.card)))
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OwnedContent(row, state, details = false)
            Text(profileText("Xem chi tiết ›", "View details ›"), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun OwnedContent(row: OwnedMembershipUi, state: MembershipUiState, details: Boolean) {
    val membership = row.membership
    val color = LocalContentColor.current
    val soft = color.copy(alpha = 0.75f)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text("KgyMs", fontWeight = FontWeight.Bold, color = soft)
        Surface(shape = RoundedCornerShape(50), color = color.copy(alpha = 0.16f), contentColor = color) {
            Text(validityText(row.validity), Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                .testTag("membership_validity_${membership.id}"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Text(row.pkg?.name ?: profileText("Thiếu thông tin gói", "Package information unavailable"),
        style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    if (row.pkg == null) {
        Text(when {
            state.packagesLoading -> profileText("Đang tải thông tin gói…", "Loading package information…")
            state.packagesError != null -> profileText("Chưa tải được thông tin gói.", "Could not load package information.")
            else -> profileText("Gói này không còn được bán.", "This package is no longer offered.")
        }, color = soft)
    } else {
        Text(packageTypeText(row.pkg.type), color = soft, fontSize = 13.sp)
        if (!row.pkg.isActive) Text(profileText("Gói đã ngừng bán, bạn vẫn dùng đến hết hạn.", "No longer on sale; you keep it until it ends."), color = soft, fontSize = 13.sp)
    }
    row.daysLeft(state.now)?.let { Text(daysLeftText(it), fontSize = 26.sp, fontWeight = FontWeight.Bold) }
    row.elapsedFraction(state.now)?.let { elapsed ->
        LinearProgressIndicator(progress = { 1f - elapsed }, modifier = Modifier.fillMaxWidth(),
            color = color, trackColor = color.copy(alpha = 0.25f))
    }
    val unset = profileText("Chưa có", "Not available")
    val startLabel = profileText("Bắt đầu", "Starts")
    val endLabel = profileText("Hết hạn", "Ends")
    Row(Modifier.fillMaxWidth()) {
        listOf(startLabel to membership.startDate.ifBlank { unset }, endLabel to membership.endDate.ifBlank { unset })
            .forEach { (label, value) ->
                Column(Modifier.weight(1f)) {
                    Text(label, color = soft, fontSize = 12.sp)
                    Text(value, fontWeight = FontWeight.SemiBold)
                }
            }
    }
    if (row.pkg?.type == PackageType.PT || membership.trainerUid.isNotBlank()) {
        TrainerText(membership.trainerUid, row.trainerName)
        val total = row.totalSessions
        val used = row.usedSessions
        val remaining = row.remainingSessions
        if (total != null && used != null && remaining != null) {
            Text(profileText("Còn $remaining/$total buổi PT (đã tập $used)", "$remaining of $total PT sessions left ($used used)"), fontWeight = FontWeight.SemiBold)
            if (used > total) Text(profileText("Số buổi đã tập vượt quá gói. Vui lòng liên hệ phòng tập.", "Used sessions exceed the total. Please contact the gym."))
        } else {
            Text(profileText("Chưa có số buổi PT.", "PT sessions unavailable."), color = soft)
        }
    }
    if (details) row.pkg?.let { PackageDescription(it) }
}

@Composable
internal fun daysLeftText(days: Int): String = if (days <= 0) profileText("Hết hạn hôm nay", "Ends today")
    else profileText("Còn $days ngày", if (days == 1) "1 day left" else "$days days left")

@Composable
private fun TrainerText(uid: String, name: String?) {
    Text(profileText("PT phụ trách: ", "Assigned PT: ") + (name ?: if (uid.isBlank()) profileText("Chưa phân công", "Not assigned")
        else profileText("Đã phân công", "Assigned")))
}

@Composable
private fun PackageDescription(pkg: GymPackage) {
    Text(profileText("Mô tả", "Description"), fontWeight = FontWeight.Bold)
    Text(pkg.description.ifBlank { profileText("Chưa có mô tả.", "No description available.") })
    Text(profileText("Quyền lợi", "Benefits"), fontWeight = FontWeight.Bold)
    if (pkg.benefits.isEmpty()) Text(profileText("Chưa có thông tin quyền lợi.", "No benefits available."))
    pkg.benefits.forEach { Text("• $it") }
}

@Composable
private fun LoadingPackages() { CircularProgressIndicator(Modifier.testTag("packages_loading")) }

@Composable
private fun LoadError(error: MembershipLoadError, onRetry: () -> Unit) {
    Column {
        Text(if (error == MembershipLoadError.Permission) profileText("Không có quyền đọc dữ liệu này. Vui lòng kiểm tra phiên đăng nhập hoặc liên hệ phòng tập.",
            "Permission denied. Check your session or contact the gym.") else profileText("Không tải được dữ liệu. Vui lòng thử lại.", "Could not load data. Please retry."), color = LocalProfilePalette.current.danger)
        TextButton(onClick = onRetry, modifier = Modifier.testTag("packages_retry")) { Text(profileText("Thử lại", "Retry")) }
    }
}

@Composable
internal fun membershipSummaryText(state: MembershipUiState): String = when {
    state.uid == null -> profileText("Chưa đăng nhập", "Not signed in")
    state.membershipsLoading -> profileText("Đang tải hội viên…", "Loading memberships…")
    state.membershipsError != null -> profileText("Không tải được hội viên", "Memberships unavailable")
    state.owned.isEmpty() -> profileText("Chưa đăng ký gói", "No memberships")
    else -> {
        val labels = mutableListOf<String>()
        for ((validity, count) in state.owned.groupingBy { it.validity }.eachCount()) {
            labels.add("$count ${validityText(validity)}")
        }
        labels.joinToString(" • ")
    }
}

@Composable
private fun packageTypeText(type: String): String = when (type) {
    PackageType.MEMBERSHIP -> profileText("Gói Membership", "Membership package")
    PackageType.PT -> profileText("Gói PT", "PT package")
    else -> profileText("Chưa rõ loại gói", "Unknown package type")
}

@Composable
internal fun validityText(validity: MembershipValidity): String = when (validity) {
    MembershipValidity.Active -> profileText("Đang hoạt động", "Active")
    MembershipValidity.Pending -> profileText("Đang chờ kích hoạt", "Pending activation")
    MembershipValidity.Frozen -> profileText("Bị đóng băng", "Frozen")
    MembershipValidity.Expired -> profileText("Hết hạn", "Expired")
    MembershipValidity.Cancelled -> profileText("Đã hủy", "Cancelled")
    MembershipValidity.NotStarted -> profileText("Chưa đến ngày bắt đầu", "Not started yet")
    MembershipValidity.PastEnd -> profileText("Đã quá hạn", "Past end date")
    MembershipValidity.InvalidDates -> profileText("Cần liên hệ phòng tập để kiểm tra", "Please ask the gym to check")
    MembershipValidity.Unknown -> profileText("Trạng thái chưa hỗ trợ", "Unsupported status")
}

@Preview(widthDp = 320, heightDp = 640, fontScale = 1.3f)
@Composable
private fun PackagesCompactLightPreview() {
    ProfileAppearance(false, "en") { MemberPackagesMembershipScreen(MembershipUiState(uid = "preview"), {}, {}) }
}
