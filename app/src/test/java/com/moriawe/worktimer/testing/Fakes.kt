package com.moriawe.worktimer.testing

import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import com.moriawe.worktimer.domain.repository.AssignmentRepository
import com.moriawe.worktimer.domain.repository.SelectedAssignmentStore
import com.moriawe.worktimer.domain.repository.TransactionRunner
import com.moriawe.worktimer.domain.repository.WorkBlockRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** A clock the test moves by hand. */
class TestClock(start: LocalDateTime) : Clock() {
    private val zone = ZoneOffset.UTC
    var now: LocalDateTime = start

    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now.toInstant(ZoneOffset.UTC)
}

class FakeAssignmentRepository : AssignmentRepository {
    private val items = MutableStateFlow<List<Assignment>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<Assignment>> = items.map { list -> list.sortedBy { it.name.lowercase() } }
    override suspend fun getAll() = items.value.sortedBy { it.name.lowercase() }
    override suspend fun getById(id: Long) = items.value.find { it.id == id }
    override suspend fun insert(assignment: Assignment): Long {
        val id = nextId++
        items.value += assignment.copy(id = id)
        return id
    }

    override suspend fun update(assignment: Assignment) {
        items.value = items.value.map { if (it.id == assignment.id) assignment else it }
    }
}

class FakeWorkBlockRepository : WorkBlockRepository {
    val items = MutableStateFlow<List<WorkBlock>>(emptyList())
    private var nextId = 1L

    override fun observeRunning() = items.map { list -> list.find { it.isRunning } }
    override suspend fun getRunning() = items.value.find { it.isRunning }
    override suspend fun getLatest() = items.value.maxByOrNull { it.start }
    override fun observeLatest() = items.map { list -> list.maxByOrNull { it.start } }
    override suspend fun getById(id: Long) = items.value.find { it.id == id }

    override fun observeBetween(from: LocalDate, to: LocalDate) = items.map { filter(it, from, to) }
    override suspend fun getBetween(from: LocalDate, to: LocalDate) = filter(items.value, from, to)

    private fun filter(list: List<WorkBlock>, from: LocalDate, to: LocalDate) =
        list.filter { !it.date.isBefore(from) && !it.date.isAfter(to) }.sortedBy { it.start }

    override suspend fun insert(block: WorkBlock): Long {
        val id = nextId++
        items.value += block.copy(id = id)
        return id
    }

    override suspend fun update(block: WorkBlock) {
        items.value = items.value.map { if (it.id == block.id) block else it }
    }

    override suspend fun delete(id: Long) {
        items.value = items.value.filterNot { it.id == id }
    }
}

class FakeSelectedAssignmentStore : SelectedAssignmentStore {
    val value = MutableStateFlow<Long?>(null)
    override fun observe() = value
    override suspend fun get() = value.value
    override suspend fun set(id: Long) {
        value.value = id
    }
}

object DirectTransactionRunner : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T = block()
}

/** Shorthand: dt("2026-12-02 08:15") */
fun dt(text: String): LocalDateTime = LocalDateTime.parse(text.replace(' ', 'T'))
