package dev.voicejournal.ui.insight

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.voicejournal.data.local.datastore.UserPreferencesManager
import dev.voicejournal.domain.model.InsightDateRangeMode
import dev.voicejournal.domain.model.StartOfWeek
import dev.voicejournal.domain.usecase.GetInsightsSummaryUseCase
import dev.voicejournal.domain.usecase.InsightsSummary
import dev.voicejournal.domain.usecase.TimePeriod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed class InsightsContentState {
    object Loading : InsightsContentState()
    data class Success(val summary: InsightsSummary) : InsightsContentState()
    data class Error(val message: String) : InsightsContentState()
}

data class InsightUiState(
    val period: TimePeriod = TimePeriod.WEEK,
    val dateRangeMode: InsightDateRangeMode = InsightDateRangeMode.LAST_DAYS,
    val isTopicsEnabled: Boolean = true,
    val isPeopleEnabled: Boolean = true,
    val isMoodEnabled: Boolean = true,
    val contentState: InsightsContentState = InsightsContentState.Loading
)

private data class InsightQueryConfig(
    val period: TimePeriod,
    val dateRangeMode: InsightDateRangeMode,
    val startOfWeek: StartOfWeek,
    val isTopicsEnabled: Boolean,
    val isPeopleEnabled: Boolean,
    val isMoodEnabled: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class InsightViewModel @Inject constructor(
    private val getInsightsSummaryUseCase: GetInsightsSummaryUseCase,
    private val userPreferencesManager: UserPreferencesManager
) : ViewModel() {

    private val _period = MutableStateFlow(TimePeriod.WEEK)
    private val _retryTrigger = MutableStateFlow(0)
    private val _uiState = MutableStateFlow(InsightUiState())
    val uiState: StateFlow<InsightUiState> = _uiState.asStateFlow()

    init {
        val prefsFlow = combine(
            userPreferencesManager.insightDateRangeMode,
            userPreferencesManager.startOfWeek,
            userPreferencesManager.isTopicsEnabled,
            userPreferencesManager.isPeopleEnabled,
            userPreferencesManager.isMoodEnabled
        ) { mode, startOfWeek, topics, people, mood ->
            InsightQueryConfig(
                period = _period.value,
                dateRangeMode = mode,
                startOfWeek = startOfWeek,
                isTopicsEnabled = topics,
                isPeopleEnabled = people,
                isMoodEnabled = mood
            )
        }

        viewModelScope.launch {
            combine(_period, _retryTrigger, prefsFlow) { period, _, prefs ->
                prefs.copy(period = period)
            }.flatMapLatest { config ->
                _uiState.update {
                    it.copy(
                        period = config.period,
                        dateRangeMode = config.dateRangeMode,
                        isTopicsEnabled = config.isTopicsEnabled,
                        isPeopleEnabled = config.isPeopleEnabled,
                        isMoodEnabled = config.isMoodEnabled
                    )
                }
                getInsightsSummaryUseCase(
                    period = config.period,
                    dateRangeMode = config.dateRangeMode,
                    startOfWeek = config.startOfWeek,
                    isTopicsEnabled = config.isTopicsEnabled,
                    isPeopleEnabled = config.isPeopleEnabled,
                    isMoodEnabled = config.isMoodEnabled
                )
                    .flowOn(Dispatchers.IO)
                    .catch { e ->
                        _uiState.update {
                            it.copy(
                                contentState = InsightsContentState.Error(
                                    e.message ?: "Failed to load insights data"
                                )
                            )
                        }
                    }
            }.collectLatest { summary ->
                _uiState.update {
                    it.copy(contentState = InsightsContentState.Success(summary))
                }
            }
        }
    }

    fun setPeriod(period: TimePeriod) {
        if (_period.value != period) {
            _period.value = period
        }
    }

    fun retry() {
        _uiState.update { it.copy(contentState = InsightsContentState.Loading) }
        _retryTrigger.value += 1
    }
}
