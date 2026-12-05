package com.kgyms.app.ui.admin.screens

import androidx.compose.foundation.lazy.items
import com.kgyms.app.ui.admin.components.AdminLazyPage
import com.kgyms.app.ui.admin.components.AdminIcons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kgyms.app.ui.admin.components.AdminChipGroup
import com.kgyms.app.ui.admin.components.AdminInsight
import com.kgyms.app.ui.admin.components.AdminListRow
import com.kgyms.app.ui.admin.components.AdminLoading
import com.kgyms.app.ui.admin.components.AdminMessage
import com.kgyms.app.ui.admin.components.AdminPage
import com.kgyms.app.ui.admin.components.AdminSearchBox
import com.kgyms.app.viewmodel.admin.ActivityLogViewModel
import com.kgyms.app.viewmodel.admin.AdminTone

@Composable
fun ActivityLogsScreen(
    viewModel: ActivityLogViewModel = viewModel()
) {
    val state by viewModel.state.collectAsState()

    AdminLazyPage(header = {
        AdminInsight("Ghi lại ai đã làm gì và lúc nào, để tra cứu khi cần.", tone = AdminTone.Info)
        Spacer(modifier = Modifier.height(10.dp))
        AdminSearchBox(state.query, viewModel::onQueryChange, "Người dùng, hành động, ngày", "admin_log_search")

        Spacer(modifier = Modifier.height(10.dp))
        AdminChipGroup(
            options = state.filters,
            isSelected = { it == state.selectedFilter },
            onSelect = viewModel::onFilterSelected,
            tagPrefix = "admin_log_filter"
        )
        Spacer(modifier = Modifier.height(12.dp))

        when {
            state.isLoading -> AdminLoading()
            state.errorMessage != null -> AdminMessage(state.errorMessage.orEmpty(), AdminTone.Critical)
            state.emptyMessage != null -> AdminMessage(state.emptyMessage.orEmpty(), icon = AdminIcons.Clock)
        }
    }) {
        if (state.isLoading || state.errorMessage != null || state.emptyMessage != null) return@AdminLazyPage
        items(state.rows, key = { it.id }, contentType = { "log" }) { row ->
            AdminListRow(title = row.title, subtitle = row.subtitle, tone = row.tone, icon = AdminIcons.Clock, accent = row.tone, highlight = state.query)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}
