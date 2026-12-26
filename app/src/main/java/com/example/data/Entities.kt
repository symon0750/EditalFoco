package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.example.domain.BlockTargetType
import com.example.domain.ReviewStatus
import com.example.domain.SessionMode
import com.example.domain.SessionSourceType
import com.example.domain.SessionStatus
import com.example.domain.TopicStatus

class AppTypeConverters {
    @TypeConverter fun fromTopicStatus(v: TopicStatus): String = v.name
    @TypeConverter fun toTopicStatus(v: String): TopicStatus = runCatching { TopicStatus.valueOf(v) }.getOrDefault(TopicStatus.NOT_STARTED)

    @TypeConverter fun fromSessionMode(v: SessionMode): String = v.name
    @TypeConverter fun toSessionMode(v: String): SessionMode = runCatching { SessionMode.valueOf(v) }.getOrDefault(SessionMode.FOCUS)

    @TypeConverter fun fromSessionStatus(v: SessionStatus): String = v.name
    @TypeConverter fun toSessionStatus(v: String): SessionStatus = runCatching { SessionStatus.valueOf(v) }.getOrDefault(SessionStatus.COMPLETED)

    @TypeConverter fun fromSessionSourceType(v: SessionSourceType): String = v.name
    @TypeConverter fun toSessionSourceType(v: String): SessionSourceType = runCatching { SessionSourceType.valueOf(v) }.getOrDefault(SessionSourceType.FREE)

    @TypeConverter fun fromReviewStatus(v: ReviewStatus): String = v.name
    @TypeConverter fun toReviewStatus(v: String): ReviewStatus = runCatching { ReviewStatus.valueOf(v) }.getOrDefault(ReviewStatus.PENDING)

    @TypeConverter fun fromBlockTargetType(v: BlockTargetType): String = v.name
    @TypeConverter fun toBlockTargetType(v: String): BlockTargetType = runCatching { BlockTargetType.valueOf(v) }.getOrDefault(BlockTargetType.APP_PACKAGE)
}

@Entity(
    tableName = "subjects",
    indices = [
        Index(value = ["name_key"]),
    ],
)
data class SubjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "color_token") val colorToken: String = "primary",
    @ColumnInfo(name = "is_archived") val isArchived: Boolean = false,
)

@Entity(
    tableName = "topics",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["subject_id"])],
)
data class TopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    val title: String,
    val status: TopicStatus = TopicStatus.NOT_STARTED,
    @ColumnInfo(name = "last_studied_at_millis") val lastStudiedAtMillis: Long? = null,
    val notes: String = "",
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "is_archived", defaultValue = "0") val isArchived: Boolean = false,
    @ColumnInfo(name = "review_intervals_csv", defaultValue = "") val reviewIntervalsCsv: String = "",
)

@Entity(
    tableName = "activity_types",
    indices = [Index(value = ["name_key"], unique = true)],
)
data class ActivityTypeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "name_key") val nameKey: String,
    @ColumnInfo(name = "icon_name") val iconName: String = "menu_book",
    @ColumnInfo(name = "is_default") val isDefault: Boolean = false,
    @ColumnInfo(name = "is_active") val isActive: Boolean = true,
)

@Entity(tableName = "study_cycles")
data class StudyCycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = false,
    @ColumnInfo(name = "current_index") val currentIndex: Int = 0,
    @ColumnInfo(name = "completed_laps") val completedLaps: Int = 0,
)

@Entity(
    tableName = "cycle_items",
    foreignKeys = [
        ForeignKey(
            entity = StudyCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycle_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["cycle_id"]),
        Index(value = ["subject_id"]),
    ],
)
data class CycleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "cycle_id") val cycleId: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "target_minutes") val targetMinutes: Int,
    @ColumnInfo(name = "accumulated_minutes") val accumulatedMinutes: Int = 0,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
)

@Entity(tableName = "weekly_schedules")
data class WeeklyScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean = false,
)

@Entity(
    tableName = "schedule_blocks",
    foreignKeys = [
        ForeignKey(
            entity = WeeklyScheduleEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["schedule_id", "day_of_week"]),
        Index(value = ["subject_id"]),
    ],
)
data class ScheduleBlockEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "schedule_id") val scheduleId: Long,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "target_minutes") val targetMinutes: Int,
    @ColumnInfo(name = "start_time_minutes") val startTimeMinutes: Int? = null,
    @ColumnInfo(name = "sort_order") val sortOrder: Int = 0,
    @ColumnInfo(name = "topic_id") val topicId: Long? = null,
)

@Entity(
    tableName = "review_tasks",
    foreignKeys = [
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["topic_id"]),
        Index(value = ["subject_id"]),
        Index(value = ["status", "due_date_epoch_day"]),
    ],
)
data class ReviewTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "subject_id") val subjectId: Long,
    @ColumnInfo(name = "due_date_epoch_day") val dueDateEpochDay: Long,
    @ColumnInfo(name = "stage_index") val stageIndex: Int = 0,
    @ColumnInfo(name = "interval_days") val intervalDays: Int = 1,
    val status: ReviewStatus = ReviewStatus.PENDING,
    val rationale: String = "",
    @ColumnInfo(name = "completed_at_millis") val completedAtMillis: Long? = null,
    @ColumnInfo(name = "source_session_id") val sourceSessionId: Long? = null,
)

@Entity(
    tableName = "study_sessions",
    foreignKeys = [
        ForeignKey(
            entity = SubjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["subject_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = TopicEntity::class,
            parentColumns = ["id"],
            childColumns = ["topic_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ActivityTypeEntity::class,
            parentColumns = ["id"],
            childColumns = ["activity_type_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = CycleItemEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycle_item_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ScheduleBlockEntity::class,
            parentColumns = ["id"],
            childColumns = ["schedule_block_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
        ForeignKey(
            entity = ReviewTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["review_task_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["started_at_millis"]),
        Index(value = ["subject_id"]),
        Index(value = ["topic_id"]),
        Index(value = ["activity_type_id"]),
        Index(value = ["cycle_item_id"]),
        Index(value = ["schedule_block_id"]),
        Index(value = ["review_task_id"]),
        Index(value = ["session_uid"], unique = true, name = "idx_study_sessions_session_uid"),
    ],
)
data class StudySessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "subject_id") val subjectId: Long? = null,
    @ColumnInfo(name = "topic_id") val topicId: Long? = null,
    @ColumnInfo(name = "activity_type_id") val activityTypeId: Long? = null,
    @ColumnInfo(name = "source_type") val sourceType: SessionSourceType = SessionSourceType.FREE,
    @ColumnInfo(name = "cycle_item_id") val cycleItemId: Long? = null,
    @ColumnInfo(name = "schedule_block_id") val scheduleBlockId: Long? = null,
    @ColumnInfo(name = "review_task_id") val reviewTaskId: Long? = null,
    val mode: SessionMode = SessionMode.FOCUS,
    val status: SessionStatus = SessionStatus.COMPLETED,
    @ColumnInfo(name = "started_at_millis") val startedAtMillis: Long,
    @ColumnInfo(name = "ended_at_millis") val endedAtMillis: Long,
    @ColumnInfo(name = "duration_seconds") val durationSeconds: Int,
    @ColumnInfo(name = "pomodoro_count") val pomodoroCount: Int = 1,
    val notes: String = "",
    @ColumnInfo(name = "session_uid") val sessionUid: String? = null,
    @ColumnInfo(name = "pending_post_summary", defaultValue = "0") val pendingPostSummary: Boolean = false,
)

@Entity(
    tableName = "block_rules",
    indices = [
        Index(value = ["target_type", "identifier"], unique = true),
    ],
)
data class BlockRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "target_type") val targetType: BlockTargetType,
    val identifier: String,
    @ColumnInfo(name = "display_label") val displayLabel: String,
    @ColumnInfo(name = "is_enabled") val isEnabled: Boolean = true,
)
