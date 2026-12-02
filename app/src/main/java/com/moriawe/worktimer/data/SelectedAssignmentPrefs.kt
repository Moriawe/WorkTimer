package com.moriawe.worktimer.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class SelectedAssignmentPrefs @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SelectedAssignmentStore {
    override fun observe(): Flow<Long?> = dataStore.data.map { it[KEY] }

    override suspend fun get(): Long? = observe().first()

    override suspend fun set(id: Long) {
        dataStore.edit { it[KEY] = id }
    }

    private companion object {
        val KEY = longPreferencesKey("selected_assignment_id")
    }
}
