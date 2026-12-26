package com.yangsong.lizhang.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yangsong.lizhang.domain.model.GiftRecordWithContact
import com.yangsong.lizhang.domain.repository.GiftRecordRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class SearchUiState(
    val query: String = "",
    val records: List<GiftRecordWithContact> = emptyList(),
    val error: Boolean = false,
    val isSearching: Boolean = false,
)

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModel(repository: GiftRecordRepository) : ViewModel() {
    private val query = MutableStateFlow("")
    private val retrySignal = RetrySignal()

    // 先取消旧订阅，再等待新词稳定。空输入只展示引导，不读取全部记录。
    private val results = query.map { it.trim() }.distinctUntilChanged().flatMapLatest { term ->
        if (term.isEmpty()) return@flatMapLatest flowOf(SearchUiState())
        retrySignal.flow(
            source = {
                flow {
                    emit(SearchUiState(query = term, isSearching = true))
                    delay(SEARCH_DEBOUNCE_MILLIS)
                    emitAll(repository.observeSearch(term).map { SearchUiState(term, it) })
                }
            },
            onError = { SearchUiState(query = term, error = true) },
        )
    }

    val uiState: StateFlow<SearchUiState> = results
        .combine(query) { result, input ->
            if (result.query == input.trim()) result.copy(query = input)
            else SearchUiState(query = input, isSearching = input.isNotBlank())
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun updateQuery(value: String) {
        if (query.value != value) query.value = value
    }

    fun retry() = retrySignal.retry()

    companion object {
        private const val SEARCH_DEBOUNCE_MILLIS = 250L

        fun factory(repository: GiftRecordRepository) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = SearchViewModel(repository) as T
        }
    }
}
