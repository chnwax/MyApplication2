package com.example.myapplication

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SecretViewModel @Inject constructor(
    private val apiService: ApiService,
    private val settingsStore: SettingsStore
) : ViewModel() {

    private val _seriesList     = MutableStateFlow<List<AnimeSeriesInfo>>(emptyList())
    val seriesList: StateFlow<List<AnimeSeriesInfo>> = _seriesList.asStateFlow()

    private val _selectedSeries = MutableStateFlow<String?>(null)
    val selectedSeries: StateFlow<String?> = _selectedSeries.asStateFlow()

    private val _textFiles      = MutableStateFlow<List<String>>(emptyList())
    val textFiles: StateFlow<List<String>> = _textFiles.asStateFlow()

    private val _fileContent    = MutableStateFlow<String?>(null)
    val fileContent: StateFlow<String?> = _fileContent.asStateFlow()

    private val _isLoading      = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isFileLoading  = MutableStateFlow(false)
    val isFileLoading: StateFlow<Boolean> = _isFileLoading.asStateFlow()

    private val _error          = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    val serverUrl: StateFlow<String> = settingsStore.serverUrl
        .stateIn(viewModelScope, SharingStarted.Eagerly, SettingsStore.DEFAULT_URL)

    val authHeader: StateFlow<String?> = settingsStore.authHeader
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun loadSeries() {
        viewModelScope.launch {
            _isLoading.value = true
            _error.value     = null
            try {
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                _seriesList.value = apiService.fetchSecretSeries(url, auth)
            } catch (e: Exception) {
                _error.value = e.message ?: "Błąd ładowania serii"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun selectSeries(name: String) {
        _selectedSeries.value = name
        _textFiles.value      = emptyList()
        _error.value          = null
        viewModelScope.launch {
            _isLoading.value = true
            try {
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                _textFiles.value = apiService.fetchSecretTextFiles(url, name, auth)
            } catch (e: Exception) {
                _error.value = e.message ?: "Błąd ładowania plików"
            } finally {
                _isLoading.value = false
            }
        }
    }

    fun loadFileContent(seriesName: String, filename: String) {
        _fileContent.value = null
        viewModelScope.launch {
            _isFileLoading.value = true
            try {
                val url  = settingsStore.serverUrl.first()
                val auth = settingsStore.authHeader.first()
                _fileContent.value = apiService.fetchSecretTextContent(url, seriesName, filename)
            } catch (e: Exception) {
                _fileContent.value = "Błąd: ${e.message}"
            } finally {
                _isFileLoading.value = false
            }
        }
    }

    fun clearSelection() {
        _selectedSeries.value = null
        _textFiles.value      = emptyList()
        _error.value          = null
    }

    fun clearFileContent() {
        _fileContent.value = null
    }
}
