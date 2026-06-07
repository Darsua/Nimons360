package com.nimons360.app.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nimons360.app.data.local.db.entity.LocationHistoryEntity
import com.nimons360.app.data.repository.LocationHistoryRepository
import com.nimons360.app.data.repository.UserRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.*
import javax.inject.Inject

data class AnalyticsUiState(
    val totalDistance: Double = 0.0,
    val monthlyAverage: Double = 0.0,
    val dailyAverage: Double = 0.0,
    val activeDays: Int = 0,
    val dailyDistances: List<DayDistance> = emptyList(),
    val recentHistory: List<LocationHistoryEntity> = emptyList()
)

data class DayDistance(
    val dayOfMonth: Int,
    val distance: Double
)

@HiltViewModel
class AnalyticsViewModel @Inject constructor(
    private val repository: LocationHistoryRepository,
    private val userRepository: UserRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnalyticsUiState())
    val uiState: StateFlow<AnalyticsUiState> = _uiState.asStateFlow()

    init {
        loadData()
    }

    private fun loadData() {
        viewModelScope.launch {
            userRepository.currentUser.collect { user ->
                val userId = user?.id ?: return@collect
                repository.getAllLocations(userId).collect { locations ->
                    processLocations(locations)
                }
            }
        }
    }

    private fun processLocations(locations: List<LocationHistoryEntity>) {
        if (locations.isEmpty()) {
            _uiState.value = AnalyticsUiState()
            return
        }

        val totalDistance = locations.sumOf { it.distanceDelta }

        // Group by day to get active days and daily distances
        val calendar = Calendar.getInstance()
        val dayGroups = locations.groupBy {
            calendar.timeInMillis = it.timestamp
            "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}-${calendar.get(Calendar.DAY_OF_MONTH)}"
        }

        val activeDays = dayGroups.size

        // Monthly grouping
        val monthGroups = locations.groupBy {
            calendar.timeInMillis = it.timestamp
            "${calendar.get(Calendar.YEAR)}-${calendar.get(Calendar.MONTH)}"
        }

        val totalMonths = monthGroups.size.toDouble().coerceAtLeast(1.0)
        val monthlyAverage = totalDistance / totalMonths

        val dailyAverage = if (activeDays > 0) totalDistance / activeDays else 0.0

        // Prepare data for graph (current month)
        val currentMonthCalendar = Calendar.getInstance()
        val currentYear = currentMonthCalendar.get(Calendar.YEAR)
        val currentMonth = currentMonthCalendar.get(Calendar.MONTH)

        val currentMonthLocations = locations.filter {
            calendar.timeInMillis = it.timestamp
            calendar.get(Calendar.YEAR) == currentYear && calendar.get(Calendar.MONTH) == currentMonth
        }

        val dailyDistancesMap = currentMonthLocations.groupBy {
            calendar.timeInMillis = it.timestamp
            calendar.get(Calendar.DAY_OF_MONTH)
        }.mapValues { entry ->
            entry.value.sumOf { it.distanceDelta }
        }

        val daysInMonth = currentMonthCalendar.getActualMaximum(Calendar.DAY_OF_MONTH)
        val dailyDistancesList = (1..daysInMonth).map { day ->
            DayDistance(day, dailyDistancesMap[day] ?: 0.0)
        }

        _uiState.value = AnalyticsUiState(
            totalDistance = totalDistance,
            monthlyAverage = monthlyAverage,
            dailyAverage = dailyAverage,
            activeDays = activeDays,
            dailyDistances = dailyDistancesList,
            recentHistory = locations.take(50)
        )
    }

    fun clearHistory() {
        viewModelScope.launch {
            userRepository.currentUser.value?.id?.let { userId ->
                repository.deleteAll(userId)
            }
        }
    }

    fun exportToCsv(): String {
        val state = _uiState.value
        val locations = state.recentHistory
        val sb = StringBuilder()

        // Summary section
        sb.append("ANALYTICS SUMMARY\n")
        sb.append("Total Distance (km),${state.totalDistance / 1000.0}\n")
        sb.append("Monthly Average (km),${state.monthlyAverage / 1000.0}\n")
        sb.append("Daily Average (km),${state.dailyAverage / 1000.0}\n")
        sb.append("Active Days,${state.activeDays}\n\n")

        // History section
        sb.append("LOCATION HISTORY\n")
        sb.append("Timestamp,Latitude,Longitude,DistanceDelta(m)\n")
        locations.forEach {
            sb.append("${it.timestamp},${it.latitude},${it.longitude},${it.distanceDelta}\n")
        }
        return sb.toString()
    }
}
