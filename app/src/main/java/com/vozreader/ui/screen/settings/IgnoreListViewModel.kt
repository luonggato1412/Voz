package com.vozreader.ui.screen.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vozreader.data.local.db.IgnoreEntity
import com.vozreader.data.repository.UserDataRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class IgnoreListViewModel @Inject constructor(
    private val userDataRepository: UserDataRepository,
) : ViewModel() {

    val rules: StateFlow<List<IgnoreEntity>> = userDataRepository.ignoreRules.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = emptyList(),
    )

    fun addKeyword(keyword: String) {
        viewModelScope.launch { userDataRepository.ignoreKeyword(keyword) }
    }

    fun addUsername(username: String) {
        viewModelScope.launch { userDataRepository.ignoreUser(userId = null, username = username) }
    }

    fun removeRule(id: Long) {
        viewModelScope.launch { userDataRepository.removeIgnoreRule(id) }
    }
}
