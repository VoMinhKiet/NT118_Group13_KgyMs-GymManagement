package com.kgyms.app.viewmodel.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kgyms.app.data.repository.ThemeRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class ThemeViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ThemeRepository(application)

    /** null = theo giao diện thiết bị. */
    val chosenDark: StateFlow<Boolean?> = repository.chosenDarkFlow()
        .stateIn(viewModelScope, SharingStarted.Eagerly, repository.chosenDark())

    fun setDark(dark: Boolean) {
        repository.setDark(dark)
    }
}
