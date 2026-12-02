package com.moriawe.worktimer.domain.model

/** A customer you work for. Never deleted, only archived, so old reports keep the name. */
data class Assignment(
    val id: Long = 0,
    val name: String,
    val isArchived: Boolean = false,
)
