/*
 * Copyright (c) 2026 Suvith Sajeev Nair
 * Slate (com.suvith.slate) — Independent Student Productivity App
 * All rights reserved.
 */
package com.srm.academia.domain

import androidx.compose.runtime.Immutable
import com.srm.academia.data.remote.FacultyLiveSearchResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class FacultyUiState(
    val query: String = "",
    val results: List<FacultyProfile> = emptyList(),
    val enrolledCount: Int = 0,
    val directoryCount: Int = 0,
    val isLoadingDirectory: Boolean = false,
    val isDirectoryLoaded: Boolean = false,
    val directoryLoadError: String? = null,
    val selectedFaculty: FacultyProfile? = null,
    val isLoadingDetails: Boolean = false
)

/**
 * Single-pipeline StateFlow coordinator unifying Room-backed Tier 1 faculty
 * (current semester professors + Faculty Advisor) with an ephemeral in-memory
 * university directory fetched on demand when Faculty Finder opens and cleared on ON_STOP.
 */
@OptIn(FlowPreview::class)
class FacultyFinderPipeline(
    private val scope: CoroutineScope,
    tier1ProfilesFlow: Flow<List<FacultyProfile>>,
    private val fetchFullDirectory: suspend (Boolean) -> FacultyLiveSearchResult,
    private val fetchProfileDetails: suspend (FacultyProfile) -> FacultyProfile,
    private val clearRepositoryEphemeral: () -> Unit = {},
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val defaultDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val debounceMs: Long = 35L
) {
    private val _queryFlow = MutableStateFlow("")
    val queryFlow: StateFlow<String> = _queryFlow.asStateFlow()

    private val ephemeralDirectoryState = MutableStateFlow<List<FacultyProfile>>(emptyList())

    private val _uiState = MutableStateFlow(FacultyUiState())
    val uiState: StateFlow<FacultyUiState> = _uiState.asStateFlow()

    @Volatile
    private var hasEmittedInitial = false

    private var directoryLoadJob: Job? = null
    private var detailJob: Job? = null

    init {
        val poolFlow = combine(
            tier1ProfilesFlow.distinctUntilChanged(),
            ephemeralDirectoryState
        ) { tier1, directory ->
            val merged = withContext(defaultDispatcher) {
                FacultySearchEngine.mergeAndDedupe(tier1 + directory)
            }
            Triple(tier1.size, directory.size, merged)
        }.flowOn(defaultDispatcher)

        val debouncedQueries = _queryFlow
            .map { it.trim() }
            .debounce { trimmed ->
                if ((trimmed.isEmpty() && !hasEmittedInitial) || debounceMs <= 0L) 0L else debounceMs
            }
            .distinctUntilChanged()

        scope.launch {
            combine(
                debouncedQueries,
                poolFlow
            ) { trimmedQuery, (enrolledCount, directoryCount, mergedPool) ->
                Triple(trimmedQuery, enrolledCount, directoryCount) to mergedPool
            }.collectLatest { (meta, mergedPool) ->
                hasEmittedInitial = true
                val (trimmedQuery, enrolledCount, directoryCount) = meta
                val ranked = withContext(defaultDispatcher) {
                    FacultySearchEngine.rankMatches(
                        query = trimmedQuery,
                        candidates = mergedPool,
                        limit = Int.MAX_VALUE,
                        alreadyDeduped = true
                    )
                }
                _uiState.update { state ->
                    state.copy(
                        results = ranked,
                        enrolledCount = enrolledCount,
                        directoryCount = directoryCount
                    )
                }
            }
        }
    }

    fun updateQuery(newQuery: String) {
        _queryFlow.value = newQuery
        _uiState.update { it.copy(query = newQuery) }
    }

    fun ensureDirectoryLoaded(forceRefresh: Boolean = false) {
        val snapshot = _uiState.value
        if (!forceRefresh && snapshot.isDirectoryLoaded && ephemeralDirectoryState.value.isNotEmpty()) {
            return
        }
        if (!forceRefresh && directoryLoadJob?.isActive == true) {
            return
        }
        directoryLoadJob?.cancel()
        directoryLoadJob = scope.launch {
            _uiState.update {
                it.copy(
                    isLoadingDirectory = true,
                    directoryLoadError = null
                )
            }
            try {
                val result = withContext(ioDispatcher) {
                    fetchFullDirectory(forceRefresh)
                }
                if (result.profiles.isNotEmpty()) {
                    ephemeralDirectoryState.value = result.profiles
                    _uiState.update {
                        it.copy(
                            isLoadingDirectory = false,
                            isDirectoryLoaded = true,
                            directoryCount = result.profiles.size,
                            directoryLoadError = null
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isLoadingDirectory = false,
                            isDirectoryLoaded = false,
                            directoryLoadError = result.errorMessage ?: "Offline or directory unreachable"
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.update {
                    it.copy(
                        isLoadingDirectory = false,
                        isDirectoryLoaded = false,
                        directoryLoadError = t.message?.ifBlank { null } ?: "Offline or directory unreachable"
                    )
                }
            }
        }
    }

    fun retryDirectoryLoad() {
        ensureDirectoryLoaded(forceRefresh = true)
    }

    fun clearEphemeralDirectory() {
        directoryLoadJob?.cancel()
        directoryLoadJob = null
        detailJob?.cancel()
        detailJob = null
        clearRepositoryEphemeral()
        _queryFlow.value = ""
        ephemeralDirectoryState.value = emptyList()
        _uiState.update { state ->
            state.copy(
                query = "",
                directoryCount = 0,
                isLoadingDirectory = false,
                isDirectoryLoaded = false,
                directoryLoadError = null,
                selectedFaculty = null,
                isLoadingDetails = false
            )
        }
    }

    fun selectFaculty(profile: FacultyProfile) {
        detailJob?.cancel()
        _uiState.update { it.copy(selectedFaculty = profile, isLoadingDetails = true) }

        detailJob = scope.launch {
            try {
                val enrichedRaw = withContext(ioDispatcher) {
                    fetchProfileDetails(profile)
                }
                val mergedEnriched = withContext(defaultDispatcher) {
                    FacultySearchEngine.mergeAndDedupe(listOf(profile, enrichedRaw)).firstOrNull()
                        ?: enrichedRaw
                }
                val currentDir = ephemeralDirectoryState.value
                if (currentDir.isNotEmpty()) {
                    val updatedDir = currentDir.map { existing ->
                        if (existing.profileUrl == profile.profileUrl && profile.profileUrl.isNotBlank() ||
                            existing.normalizedKey == profile.normalizedKey ||
                            existing.id == profile.id
                        ) {
                            mergedEnriched
                        } else {
                            existing
                        }
                    }
                    ephemeralDirectoryState.value = updatedDir
                }
                _uiState.update { state ->
                    val currentSelected = state.selectedFaculty
                    val stillMatches = currentSelected != null &&
                        (currentSelected.normalizedKey == profile.normalizedKey || currentSelected.id == profile.id)
                    state.copy(
                        selectedFaculty = if (stillMatches) mergedEnriched else currentSelected,
                        isLoadingDetails = false,
                        results = state.results.map { existing ->
                            if (existing.normalizedKey == profile.normalizedKey || existing.id == profile.id) {
                                mergedEnriched
                            } else {
                                existing
                            }
                        }
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingDetails = false) }
            }
        }
    }

    fun clearSelection() {
        detailJob?.cancel()
        _uiState.update { it.copy(selectedFaculty = null, isLoadingDetails = false) }
    }
}
