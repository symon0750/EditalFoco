package com.example.data

import com.example.domain.ActivityType
import com.example.domain.BlockRule
import com.example.domain.CycleItem
import com.example.domain.ReviewTask
import com.example.domain.ScheduleBlock
import com.example.domain.StudyCycle
import com.example.domain.StudySession
import com.example.domain.Subject
import com.example.domain.Topic
import com.example.domain.TopicReviewSummary
import com.example.domain.WeeklySchedule

internal fun SubjectWithStatsRow.toDomain() = Subject(
    id = id,
    name = name,
    colorToken = colorToken,
    isArchived = isArchived,
    topicCount = topicCount,
    studiedTopicCount = studiedTopicCount,
)

internal fun TopicEntity.toDomain() = Topic(
    id = id,
    subjectId = subjectId,
    title = title,
    status = status,
    lastStudiedAtMillis = lastStudiedAtMillis,
    notes = notes,
    sortOrder = sortOrder,
    isArchived = isArchived,
    reviewIntervalsCsv = reviewIntervalsCsv,
)

internal fun ActivityTypeEntity.toDomain() = ActivityType(
    id = id,
    name = name,
    iconName = iconName,
    isDefault = isDefault,
    isActive = isActive,
)

internal fun StudyCycleEntity.toDomain() = StudyCycle(
    id = id,
    name = name,
    isActive = isActive,
    currentIndex = currentIndex,
    completedLaps = completedLaps,
)

internal fun CycleItemRow.toDomain() = CycleItem(
    id = id,
    cycleId = cycleId,
    subjectId = subjectId,
    targetMinutes = targetMinutes,
    accumulatedMinutes = accumulatedMinutes,
    sortOrder = sortOrder,
    subjectName = subjectName,
    subjectColorToken = subjectColorToken,
)

internal fun WeeklyScheduleEntity.toDomain() = WeeklySchedule(
    id = id,
    name = name,
    isActive = isActive,
)

internal fun ScheduleBlockRow.toDomain() = ScheduleBlock(
    id = id,
    scheduleId = scheduleId,
    dayOfWeek = dayOfWeek,
    subjectId = subjectId,
    targetMinutes = targetMinutes,
    startTimeMinutes = startTimeMinutes,
    sortOrder = sortOrder,
    topicId = topicId,
    subjectName = subjectName,
    subjectColorToken = subjectColorToken,
)

internal fun ReviewTaskRow.toDomain() = ReviewTask(
    id = id,
    topicId = topicId,
    subjectId = subjectId,
    dueDateEpochDay = dueDateEpochDay,
    stageIndex = stageIndex,
    intervalDays = intervalDays,
    status = status,
    rationale = rationale,
    completedAtMillis = completedAtMillis,
    sourceSessionId = sourceSessionId,
    topicTitle = topicTitle,
    subjectName = subjectName,
    subjectColorToken = subjectColorToken,
)

internal fun TopicReviewSummaryRow.toDomain() = TopicReviewSummary(
    topicId = topicId,
    subjectId = subjectId,
    subjectName = subjectName,
    subjectColorToken = subjectColorToken,
    topicTitle = topicTitle,
    reviewIntervalsCsv = reviewIntervalsCsv,
    nextPendingDueDay = nextPendingDueDay,
    hasOverdue = hasOverdue,
    hasToday = hasToday,
    completedCount = completedCount,
)

internal fun StudySessionRow.toDomain() = StudySession(
    id = id,
    subjectId = subjectId,
    topicId = topicId,
    activityTypeId = activityTypeId,
    sourceType = sourceType,
    cycleItemId = cycleItemId,
    scheduleBlockId = scheduleBlockId,
    reviewTaskId = reviewTaskId,
    mode = mode,
    status = status,
    startedAtMillis = startedAtMillis,
    endedAtMillis = endedAtMillis,
    durationSeconds = durationSeconds,
    pomodoroCount = pomodoroCount,
    notes = notes,
    sessionUid = sessionUid,
    pendingPostSummary = pendingPostSummary,
    subjectName = subjectName,
    topicTitle = topicTitle,
    activityTypeName = activityTypeName,
)

internal fun BlockRuleEntity.toDomain() = BlockRule(
    id = id,
    targetType = targetType,
    identifier = identifier,
    displayLabel = displayLabel,
    isEnabled = isEnabled,
)
