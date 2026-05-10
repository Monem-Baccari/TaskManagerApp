package com.example.taskmanagerapp

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) var id: Int = 0,
    var title: String,
    var description: String,
    var isDone: Boolean = false,
    var priority: Int = 1, // 0: Faible, 1: Moyenne, 2: Haute
    var dueDate: Long = 0L,
    var category: String = "Personnel",
    var creationDate: Long = System.currentTimeMillis(),
    var isDeleted: Boolean = false,
    var deletionDate: Long = 0L,
    var attachmentPath: String? = null,
    var subTasksJson: String? = null,
    var recurrenceRule: String? = null, // Ex: "Jamais", "Tous les jours", etc.
    var updatedAt: Long = System.currentTimeMillis()
)