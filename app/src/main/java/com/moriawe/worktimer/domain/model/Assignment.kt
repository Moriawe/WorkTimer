package com.moriawe.worktimer.domain.model

data class Assignment(
    val id: Long = 0,
    val name: String,
    val isArchived: Boolean = false,
)
