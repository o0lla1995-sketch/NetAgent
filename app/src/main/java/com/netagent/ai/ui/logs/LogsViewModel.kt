package com.netagent.ai.ui.logs

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.netagent.ai.NetAgentApp
import com.netagent.ai.data.db.AttemptLogEntity
import com.netagent.ai.data.db.RunEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class LogsViewModel(app: Application) : AndroidViewModel(app) {

    private val db = (app as NetAgentApp).db

    val selectedRunId = MutableStateFlow<Long?>(null)

    val runs: StateFlow<List<RunEntity>> =
        db.runDao().observeRecent(50)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val attempts: StateFlow<List<AttemptLogEntity>> =
        selectedRunId
            .flatMapLatest { id ->
                if (id == null) kotlinx.coroutines.flow.flowOf(emptyList())
                else db.logDao().observeForRun(id)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectRun(id: Long?) {
        selectedRunId.value = id
    }
}
