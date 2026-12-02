package com.moriawe.worktimer.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.moriawe.worktimer.domain.model.Assignment
import com.moriawe.worktimer.domain.model.WorkBlock
import java.time.LocalDateTime

@Entity(tableName = "assignment")
data class AssignmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
)

@Entity(
    tableName = "work_block",
    foreignKeys = [
        ForeignKey(
            entity = AssignmentEntity::class,
            parentColumns = ["id"],
            childColumns = ["assignment_id"],
            // Assignments are archived, never deleted, so a delete here would be a bug.
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("assignment_id"), Index("start_time")],
)
data class WorkBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "assignment_id") val assignmentId: Long,
    @ColumnInfo(name = "start_time") val start: LocalDateTime,
    @ColumnInfo(name = "stop_time") val stop: LocalDateTime?,
    @ColumnInfo(name = "auto_stopped") val autoStopped: Boolean = false,
)

fun AssignmentEntity.toDomain() = Assignment(id = id, name = name, isArchived = isArchived)
fun Assignment.toEntity() = AssignmentEntity(id = id, name = name, isArchived = isArchived)

fun WorkBlockEntity.toDomain() =
    WorkBlock(id = id, assignmentId = assignmentId, start = start, stop = stop, autoStopped = autoStopped)

fun WorkBlock.toEntity() =
    WorkBlockEntity(id = id, assignmentId = assignmentId, start = start, stop = stop, autoStopped = autoStopped)
