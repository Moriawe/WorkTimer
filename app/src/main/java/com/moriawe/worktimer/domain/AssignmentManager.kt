package com.moriawe.worktimer.domain

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.TransactionRunner
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

sealed interface NameResult {
    data class Ok(val id: Long) : NameResult
    data object Blank : NameResult
    data object TooLong : NameResult

    /** Another assignment already has this name (ignoring case). It may be archived. */
    data class Duplicate(val existing: Assignment) : NameResult
}

sealed interface ArchiveResult {
    data object Ok : ArchiveResult

    /** The timer is running on this assignment; stop or switch first. */
    data object IsRunning : ArchiveResult
    data object NotFound : ArchiveResult
}

/** Adding, renaming and archiving assignments, with the naming rules in one place. */
class AssignmentManager @Inject constructor(
    private val assignments: AssignmentRepository,
    private val blocks: WorkBlockRepository,
    private val transaction: TransactionRunner,
) {
    fun observeAll(): Flow<List<Assignment>> = assignments.observeAll()

    suspend fun add(rawName: String): NameResult = transaction.run {
        when (val check = checkName(rawName, excludeId = null)) {
            is NameCheck.Invalid -> check.result
            is NameCheck.Valid -> NameResult.Ok(assignments.insert(Assignment(name = check.name)))
        }
    }

    suspend fun rename(id: Long, rawName: String): NameResult = transaction.run {
        val current = assignments.getById(id) ?: return@run NameResult.Blank
        when (val check = checkName(rawName, excludeId = id)) {
            is NameCheck.Invalid -> check.result
            is NameCheck.Valid -> {
                assignments.update(current.copy(name = check.name))
                NameResult.Ok(id)
            }
        }
    }

    suspend fun setArchived(id: Long, archived: Boolean): ArchiveResult = transaction.run {
        val current = assignments.getById(id) ?: return@run ArchiveResult.NotFound
        if (archived && blocks.getRunning()?.assignmentId == id) return@run ArchiveResult.IsRunning
        assignments.update(current.copy(isArchived = archived))
        ArchiveResult.Ok
    }

    private sealed interface NameCheck {
        data class Valid(val name: String) : NameCheck
        data class Invalid(val result: NameResult) : NameCheck
    }

    private suspend fun checkName(rawName: String, excludeId: Long?): NameCheck {
        // Trim and collapse inner whitespace so "Acme  AB " and "Acme AB" count as the same.
        val name = rawName.trim().replace(Regex("\\s+"), " ")
        if (name.isEmpty()) return NameCheck.Invalid(NameResult.Blank)
        if (name.length > MAX_NAME_LENGTH) return NameCheck.Invalid(NameResult.TooLong)

        val duplicate = assignments.getAll().find { it.id != excludeId && it.name.equals(name, ignoreCase = true) }
        return if (duplicate != null) NameCheck.Invalid(NameResult.Duplicate(duplicate)) else NameCheck.Valid(name)
    }

    companion object {
        const val MAX_NAME_LENGTH = 50
    }
}
