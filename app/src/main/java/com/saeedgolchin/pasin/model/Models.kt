package com.saeedgolchin.pasin.model

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Entity(tableName = "alarms")
data class AlarmItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hour: Int,
    val minute: Int,
    val label: String = "",
    val repeatDaysCsv: String = "",
    val enabled: Boolean = true,
    val autoDeleteOnce: Boolean = false,
    val snoozeMinutes: Int = 5,
    val soundUri: String? = null,
    @ColumnInfo(defaultValue = "1") val vibration: Boolean = true,
    @ColumnInfo(defaultValue = "1") val gradualVolume: Boolean = true,
    @ColumnInfo(defaultValue = "100") val volumePercent: Int = 100,
    @ColumnInfo(defaultValue = "5") val ringMinutes: Int = 5,
    val dateEpochDay: Long? = null,
    val skipEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "5") val snoozeLimit: Int = 5,
    @ColumnInfo(defaultValue = "0") val advanceMinutes: Int = 0,
    @ColumnInfo(defaultValue = "0") val explicitDate: Boolean = false,
    @ColumnInfo(defaultValue = "'weekly'") val repeatMode: String = "weekly",
    val repeatAnchorEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "1") val cycleOnDays: Int = 1,
    @ColumnInfo(defaultValue = "1") val cycleOffDays: Int = 1,
    val overrideEpochDay: Long? = null,
    val overrideMinuteOfDay: Int? = null,
    val lastOccurrenceEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val flexibleSnooze: Boolean = false,
    @ColumnInfo(defaultValue = "0") val speakLabel: Boolean = false,
    @ColumnInfo(defaultValue = "0") val alarmGroupId: Long = 0,
    val pauseUntilEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "''") val exceptionDaysCsv: String = "",
    @ColumnInfo(defaultValue = "''") val randomSoundsCsv: String = "",
    @ColumnInfo(defaultValue = "0") val wakeCheck: Boolean = false,
    @ColumnInfo(defaultValue = "'slide'") val stopMethod: String = "slide"
) {
    fun repeatDays(): Set<Int> =
        repeatDaysCsv.split(",")
            .mapNotNull { it.trim().toIntOrNull() }
            .filter { it in 1..7 }
            .toSet()

    fun exceptionDays(): Set<Long> = exceptionDaysCsv.split(",").mapNotNull{it.toLongOrNull()}.toSet()
    fun isPaused(day:Long=LocalDate.now().toEpochDay()):Boolean = pauseUntilEpochDay?.let{it>day}==true
    fun isExcludedDate(day:Long):Boolean = isPaused(day) || day in exceptionDays()
    fun randomSounds():List<String> = randomSoundsCsv.split(",").filter{it.isNotBlank()}.distinct()

    fun duplicate():AlarmItem = copy(id=0,enabled=true,dateEpochDay=null,explicitDate=false,
        skipEpochDay=null,overrideEpochDay=null,overrideMinuteOfDay=null,lastOccurrenceEpochDay=null,pauseUntilEpochDay=null)

    fun isRepeating(): Boolean = repeatDays().isNotEmpty() ||
        (repeatAnchorEpochDay != null && repeatMode in setOf("cycle","monthly"))

    fun withoutOverride(): AlarmItem = copy(overrideEpochDay=null,overrideMinuteOfDay=null)

    fun matchesRepeatDate(date: LocalDate): Boolean {
        val anchor=repeatAnchorEpochDay
        val day=date.toEpochDay()
        if(anchor!=null && repeatMode=="cycle") {
            val on=cycleOnDays.coerceIn(1,365)
            val off=cycleOffDays.coerceIn(1,365)
            return day>=anchor && (day-anchor)%(on+off)<on
        }
        if(anchor!=null && repeatMode=="monthly") {
            return day>=anchor && date.dayOfMonth==minOf(LocalDate.ofEpochDay(anchor).dayOfMonth,date.lengthOfMonth())
        }
        val code=(date.dayOfWeek.value+1)%7+1
        return code in repeatDays()
    }

    fun nextOccurrenceDate(now: LocalDateTime = LocalDateTime.now()): Long {
        val date = now.toLocalDate()
        return (if (date.atTime(hour, minute).isAfter(now)) date else date.plusDays(1)).toEpochDay()
    }

    // Only an intentionally selected date survives edits to the hour/minute.
    // The actual scheduled date is stored separately so restores never roll a missed alarm into tomorrow.
    fun prepareForScheduling(now: LocalDateTime = LocalDateTime.now()): AlarmItem {
        if (isRepeating()) return copy(dateEpochDay = null, explicitDate = false)
        val fixed = explicitDate && dateEpochDay != null
        return copy(dateEpochDay = if (fixed) dateEpochDay else nextOccurrenceDate(now), explicitDate = fixed)
    }

    fun withEditedTime(hour: Int, minute: Int): AlarmItem =
        if(this.hour==hour && this.minute==minute) this else withoutOverride().copy(hour = hour, minute = minute, dateEpochDay = if (explicitDate) dateEpochDay else null, lastOccurrenceEpochDay=null)

    fun shouldAutoDeleteAfterStop(): Boolean = autoDeleteOnce && !enabled && !isRepeating()

    fun formattedTime(): String =
        String.format("%02d:%02d", hour, minute)
}

@Entity(tableName = "alarm_groups")
data class AlarmGroup(@PrimaryKey(autoGenerate=true) val id:Long=0,val name:String)

@Entity(tableName = "tasks")
data class TaskItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val totalDays: Int = 1,
    val startDateEpochDay: Long = LocalDate.now().toEpochDay(),
    val scheduledHour: Int? = null,
    val scheduledMinute: Int? = null,
    val lockBeforeTime: Boolean = false,
    val completedDaysCsv: String = "",
    @ColumnInfo(defaultValue = "0") val paused: Boolean = false,
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    @ColumnInfo(defaultValue = "''") val skippedDaysCsv: String = "",
    val dueEpochDay: Long? = null,
    val reminderEpochDay: Long? = null,
    val completedEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val important: Boolean = false,
    val myDayEpochDay: Long? = null,
    @ColumnInfo(defaultValue = "0") val listId: Long = 0,
    @ColumnInfo(defaultValue = "''") val notes: String = "",
    @ColumnInfo(defaultValue = "''") val stepsData: String = "",
    @ColumnInfo(defaultValue = "'none'") val repeatRule: String = "none",
    @ColumnInfo(defaultValue = "1") val repeatInterval: Int = 1
) {
    fun completedDays(): Set<Long> =
        completedDaysCsv.split(",")
            .mapNotNull { it.trim().toLongOrNull() }
            .toSet()

    fun skippedDays(): Set<Long> =
        skippedDaysCsv.split(",").mapNotNull { it.toLongOrNull() }.toSet()

    val isHabit: Boolean get() = totalDays > 1

    fun isInPeriod(day: Long): Boolean =
        !isHabit || (day >= startDateEpochDay && day - startDateEpochDay < totalDays.coerceAtLeast(1))

    fun isDone(day: Long = LocalDate.now().toEpochDay()): Boolean =
        if (isHabit) day in completedDays() else completedEpochDay != null || completedDays().isNotEmpty()

    fun isExpiredHabit(day: Long): Boolean = isHabit && day >= startDateEpochDay + totalDays

    fun isActiveOn(day: Long): Boolean =
        !paused && !archived && isInPeriod(day) && day !in skippedDays() && (isHabit || !isDone(day))

    fun canToggleCompletion(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val day=now.toLocalDate().toEpochDay()
        if(archived) return false
        if(isHabit) return isInPeriod(day) && day !in skippedDays() && !isLockedNow(now.toLocalDate(),now.toLocalTime())
        return isDone(day) || !isLockedNow(now.toLocalDate(),now.toLocalTime())
    }

    fun reminderDate(): Long? = if(hasTime()) reminderEpochDay ?: startDateEpochDay else null

    fun steps(): List<TaskStep> = TaskStep.decode(stepsData)

    fun inMyDay(day: Long): Boolean = myDayEpochDay == day ||
        (dueEpochDay == day || (isHabit && isInPeriod(day) && day !in skippedDays()))

    // Normal tasks never expire simply because the due date passes.
    // Completing a repeating task advances its occurrence and clears its checklist.
    fun toggleCompletion(now: LocalDateTime = LocalDateTime.now()): TaskItem {
        if(!canToggleCompletion(now)) return this
        val today=now.toLocalDate().toEpochDay()
        if(isHabit) {
            val days=completedDays().toMutableSet()
            if(!days.add(today))days.remove(today)
            return copy(completedDaysCsv=days.sorted().joinToString(","))
        }
        if(isDone(today)) return copy(completedEpochDay=null,completedDaysCsv="")
        if(repeatRule=="none") return copy(completedEpochDay=today,completedDaysCsv="")
        val anchor=dueEpochDay ?: reminderDate() ?: today
        val next=nextTaskOccurrence(anchor,today,repeatRule,repeatInterval) ?: return copy(completedEpochDay=today,completedDaysCsv="")
        val nextReminder=reminderDate()?.let { old -> next+(old-anchor) }
        return copy(
            dueEpochDay=next, reminderEpochDay=nextReminder, startDateEpochDay=next,
            completedEpochDay=null, completedDaysCsv="", myDayEpochDay=null,
            stepsData=TaskStep.encode(steps().map{it.copy(done=false)})
        )
    }

    fun hasTime(): Boolean = scheduledHour != null && scheduledMinute != null

    fun formattedTime(): String? =
        if (scheduledHour != null && scheduledMinute != null) {
            String.format("%02d:%02d", scheduledHour, scheduledMinute)
        } else null

    fun currentDayNumber(todayEpochDay: Long = LocalDate.now().toEpochDay()): Int {
        val diff = (todayEpochDay - startDateEpochDay).toInt() + 1
        return diff.coerceIn(1, totalDays.coerceAtLeast(1))
    }

    fun isCompletedOn(epochDay: Long = LocalDate.now().toEpochDay()): Boolean =
        if(isHabit) completedDays().contains(epochDay) else (completedEpochDay ?: completedDays().maxOrNull()) == epochDay

    fun isLockedNow(
        nowDate: LocalDate = LocalDate.now(),
        nowTime: LocalTime = LocalTime.now()
    ): Boolean {
        val h = scheduledHour ?: return false
        val m = scheduledMinute ?: return false
        val todayEpoch = nowDate.toEpochDay()
        if(!lockBeforeTime) return false
        val date = if(isHabit) startDateEpochDay else reminderDate() ?: startDateEpochDay
        if (todayEpoch < date) return true
        val target = LocalTime.of(h, m)
        return (isHabit || todayEpoch==date) && nowTime.isBefore(target)
    }

    fun completedCount(): Int = completedDays().count { isInPeriod(it) }
}

@Entity(tableName = "snoozes", primaryKeys = ["kind", "itemId"])
data class SnoozeItem(
    val kind: String,
    val itemId: Long,
    val triggerAt: Long,
    @ColumnInfo(defaultValue = "1") val count: Int = 1
)

@Entity(tableName = "todo_lists")
data class TodoList(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String)

data class TaskStep(val title: String, val done: Boolean = false) {
    companion object {
        fun encode(steps: List<TaskStep>): String = steps.joinToString("\n") {
            (if(it.done) "1:" else "0:") + java.util.Base64.getEncoder().encodeToString(it.title.toByteArray(Charsets.UTF_8))
        }
        fun decode(data: String): List<TaskStep> = data.lineSequence().mapNotNull { line ->
            if(line.length<3 || line[1]!=':') null else runCatching {
                TaskStep(String(java.util.Base64.getDecoder().decode(line.substring(2)),Charsets.UTF_8),line[0]=='1')
            }.getOrNull()
        }.toList()
    }
}

// Advance from the old due date, not the completion date. Skip elapsed occurrences.
fun nextTaskOccurrence(anchor: Long, today: Long, rule: String, interval: Int = 1): Long? {
    val start=LocalDate.ofEpochDay(anchor)
    val threshold=LocalDate.ofEpochDay(maxOf(today,anchor))
    if(rule=="daily" || rule=="custom" || rule=="weekly") {
        val stride=when(rule) { "weekly" -> 7L; "custom" -> interval.coerceIn(1,3650).toLong(); else -> 1L }
        return anchor+((threshold.toEpochDay()-anchor)/stride+1)*stride
    }
    if(rule=="weekdays") {
        var date=threshold.plusDays(1)
        while(date.dayOfWeek.value>5) date=date.plusDays(1)
        return date.toEpochDay()
    }
    if(rule=="monthly" || rule=="yearly") {
        var count=if(rule=="monthly")
            ((threshold.year-start.year)*12+threshold.monthValue-start.monthValue).coerceAtLeast(1).toLong()
            else (threshold.year-start.year).coerceAtLeast(1).toLong()
        fun candidate(n:Long)=if(rule=="monthly")start.plusMonths(n) else start.plusYears(n)
        while(!candidate(count).isAfter(threshold)) count++
        return candidate(count).toEpochDay()
    }
    return null
}

fun TaskItem.matchesTodoView(view: String, today: Long, query: String = ""): Boolean {
    val inArchive=archived || isExpiredHabit(today)
    if(view=="archived") { if(!inArchive)return false }
    else if(inArchive) return false
    val matches=when {
        view=="archived" || view=="all" -> true
        view=="today" -> inMyDay(today)
        view=="important" -> important && !isDone(today)
        view=="planned" -> !isDone(today) && (dueEpochDay!=null || hasTime() || isHabit)
        view=="completed" -> isDone(today)
        view.startsWith("list:") -> listId==view.substringAfter(':').toLongOrNull()
        else -> true
    }
    val q=query.trim()
    return matches && (q.isEmpty() || title.contains(q,true) || notes.contains(q,true) || steps().any{it.title.contains(q,true)})
}
