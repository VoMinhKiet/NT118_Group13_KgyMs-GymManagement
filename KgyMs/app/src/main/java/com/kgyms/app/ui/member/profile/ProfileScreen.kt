package com.kgyms.app.ui.member.profile

import com.kgyms.app.ui.member.MemberButton as Button
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.HorizontalDivider
import com.kgyms.app.viewmodel.membership.elapsedFraction
import com.kgyms.app.viewmodel.membership.daysLeft
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kgyms.app.R
import com.kgyms.app.ui.member.MemberFeatureCard
import com.kgyms.app.ui.member.MemberFeatureMuted
import com.kgyms.app.ui.theme.KgyMsTheme
import com.kgyms.app.data.model.EmptyProfile
import com.kgyms.app.data.model.ProfileUiData
import com.kgyms.app.viewmodel.membership.MembershipUiState

@Composable
fun ProfileScreen(
    onAction: (ProfileAction) -> Unit,
    modifier: Modifier = Modifier,
    profile: ProfileUiData = EmptyProfile,
    avatarUri: String? = null,
    membershipState: MembershipUiState? = null,
    bottomBar: @Composable () -> Unit = {},
    isTrainer: Boolean = false,
    onInBody: (() -> Unit)? = null,
) {
    val membershipSummary = if (membershipState != null) membershipSummaryText(membershipState)
        else if (profile.isRealAccount) profileText("Đang tải hội viên…", "Loading memberships…")
        else profileText("Chưa đăng nhập", "Not signed in")
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = LocalProfilePalette.current.background,
        contentColor = LocalProfilePalette.current.text,
        bottomBar = bottomBar,
    ) { contentPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(contentPadding).testTag("profile_list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(profileText("Hồ sơ", "Profile"), fontSize = 26.sp, fontWeight = FontWeight.Bold)
                    Image(painterResource(R.drawable.profile_kgyms_logo), "KgyMs", Modifier.size(width = 48.dp, height = 36.dp))
                }
            }
            item {
                MemberFeatureCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ProfileAvatar(
                        avatarUri = avatarUri,
                        initials = profile.initials,
                        modifier = Modifier.size(80.dp).testTag("profile_avatar_edit"),
                        editable = true,
                        onClick = { onAction(ProfileAction.EditProfile) },
                    )
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(profile.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(profile.email, color = MemberFeatureMuted, style = MaterialTheme.typography.bodySmall)
                    }
                }
                }
            }
            if (profile.isRealAccount) item(key = "account_details") { BodySummary(profile) }
            item { MembershipHighlight(membershipState, membershipSummary) { onAction(ProfileAction.Membership) } }
            item {
                ProfileSectionTitle(profileText("Tài khoản", "Account"))
                ProfileGroup {
                    ProfileSettingRow(profileText("Thông tin cá nhân", "Personal Information"), modifier = Modifier.testTag("action_EditProfile")) { onAction(ProfileAction.EditProfile) }
                    ProfileDivider()
                    ProfileSettingRow(profileText("Mục tiêu tập luyện", "Fitness Goals"), modifier = Modifier.testTag("action_FitnessGoals")) { onAction(ProfileAction.FitnessGoals) }
                    if (onInBody != null) {
                        ProfileDivider()
                        ProfileSettingRow(profileText("Kết quả InBody", "InBody results"), modifier = Modifier.testTag("action_InBody")) { onInBody() }
                    }
                }
            }
            if (isTrainer) item {
                ProfileSectionTitle(profileText("Huấn luyện viên", "Trainer"))
                ProfileGroup {
                    ProfileSettingRow(profileText("Quản lý lịch tập", "Training schedule"), modifier = Modifier.testTag("action_TrainerSchedule")) { onAction(ProfileAction.TrainerSchedule) }
                }
            }
            item {
                ProfileSectionTitle(profileText("Ứng dụng", "App"))
                ProfileGroup {
                    ProfileSettingRow(profileText("Thông báo", "Notifications"), modifier = Modifier.testTag("action_NotificationSettings")) { onAction(ProfileAction.NotificationSettings) }
                    ProfileDivider()
                    ProfileSettingRow(profileText("Cài đặt", "Settings"), modifier = Modifier.testTag("action_Settings")) { onAction(ProfileAction.Settings) }
                }
            }
            item {
                ProfileSectionTitle(profileText("Hỗ trợ", "Support"))
                ProfileGroup {
                    ProfileSettingRow(profileText("Trợ giúp & hỗ trợ", "Help & Support"), modifier = Modifier.testTag("action_HelpAndSupport")) { onAction(ProfileAction.HelpAndSupport) }
                }
            }
            item {
                Button(
                    onClick = { onAction(ProfileAction.Logout) },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).testTag("action_Logout"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = LocalProfilePalette.current.dangerBackground,
                        contentColor = LocalProfilePalette.current.danger,
                    ),
                ) {
                    Text(profileText("Đăng xuất", "Log Out"), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }
    }
}

/** Tuổi / cân nặng / chiều cao dạng ba cột (như số liệu trang cá nhân), thông tin liên hệ bên dưới. */
@Composable
private fun BodySummary(profile: ProfileUiData) {
    val muted = LocalProfilePalette.current.muted
    ProfileCard {
        Row(Modifier.fillMaxWidth()) {
            listOf(
                profileText("Tuổi", "Age") to profile.age,
                profileText("Cân nặng", "Weight") to profile.weight,
                profileText("Chiều cao", "Height") to profile.height,
            ).forEach { (label, value) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Text(label, color = muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        HorizontalDivider(color = LocalProfilePalette.current.border)
        listOf(
            profileText("Số điện thoại", "Phone") to profile.phone,
            profileText("Ngày sinh", "Date of birth") to profile.birthday,
            profileText("Giới tính", "Gender") to profile.gender,
        ).forEach { (label, value) ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, Modifier.weight(1f), color = muted, fontSize = 14.sp)
                Text(value, fontSize = 14.sp)
            }
        }
    }
}

/** Gói đang dùng, nổi bật ngay đầu trang. */
@Composable
private fun MembershipHighlight(state: MembershipUiState?, summary: String, onClick: () -> Unit) {
    val p = LocalProfilePalette.current
    val current = state?.owned?.firstOrNull()
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().testTag("action_Membership"),
        shape = RoundedCornerShape(16.dp),
        color = p.tint,
        contentColor = p.text,
        border = BorderStroke(1.dp, p.accent),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(profileText("Gói tập & hội viên", "Packages & Membership"), color = p.accent,
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            current?.pkg?.let { Text(it.name, fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            if (state != null && current != null) {
                current.daysLeft(state.now)?.let { Text(daysLeftText(it), fontSize = 14.sp) }
                current.elapsedFraction(state.now)?.let { elapsed ->
                    LinearProgressIndicator(progress = { 1f - elapsed }, modifier = Modifier.fillMaxWidth())
                }
            }
            Text(summary, color = p.muted, fontSize = 12.sp)
        }
    }
}

@Preview(name = "Member Profile", showBackground = true, widthDp = 390, heightDp = 844)
@Preview(name = "Small screen", showBackground = true, widthDp = 320, heightDp = 640)
@Composable
private fun ProfileScreenPreview() {
    KgyMsTheme {
        MemberShellAppearance(dark = true, language = "en") {
            ProfileScreen(onAction = {})
        }
    }
}
