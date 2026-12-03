package com.saeedgolchin.pasin

import com.saeedgolchin.pasin.alarm.AlarmScheduler
import com.saeedgolchin.pasin.model.*
import org.junit.Test
import org.junit.Assert.*
import java.time.*

class TodoTaskTest {
    private val now=LocalDateTime.of(2026,12,3,10,0)
    private val today=now.toLocalDate().toEpochDay()
    private fun epoch(date:LocalDateTime)=date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test fun overdueNormalTaskRemainsVisibleAndCanBeCompleted(){
        val task=TaskItem(title="Overdue",startDateEpochDay=today-10,dueEpochDay=today-8)
        assertTrue(task.matchesTodoView("all",today))
        assertTrue(task.matchesTodoView("planned",today))
        assertFalse(task.isExpiredHabit(today))
        assertTrue(task.canToggleCompletion(now))
        val done=task.toggleCompletion(now)
        assertTrue(done.isDone(today+1))
        assertTrue(done.matchesTodoView("completed",today+1))
        assertFalse(done.toggleCompletion(now.plusDays(2)).isDone(today+2))
    }
    @Test fun normalTaskWithoutDueDateNeverExpires(){
        assertTrue(TaskItem(title="Inbox",startDateEpochDay=today-90).matchesTodoView("all",today))
    }
    @Test fun independentReminderUsesSelectedDateRatherThanDueDate(){
        val task=TaskItem(title="Call",startDateEpochDay=today-4,dueEpochDay=today+3,
            scheduledHour=11,scheduledMinute=30,reminderEpochDay=today+1)
        assertEquals(epoch(now.plusDays(1).withHour(11).withMinute(30)),AlarmScheduler.nextTriggerMillisForTask(task,now))
    }
    @Test fun reminderDoesNotRollIntoTomorrow(){
        val task=TaskItem(title="Call",startDateEpochDay=today,scheduledHour=9,scheduledMinute=0,reminderEpochDay=today)
        assertNull(AlarmScheduler.nextTriggerMillisForTask(task,now))
    }
    @Test fun completedNormalTaskCancelsFutureReminder(){
        val task=TaskItem(title="Call",startDateEpochDay=today,scheduledHour=11,scheduledMinute=0,reminderEpochDay=today)
        assertNull(AlarmScheduler.nextTriggerMillisForTask(task.toggleCompletion(now),now))
    }
    @Test fun pausedReminderDoesNotPreventTaskCompletion(){
        val task=TaskItem(title="Paused",paused=true,scheduledHour=11,scheduledMinute=0,reminderEpochDay=today)
        assertNull(AlarmScheduler.nextTriggerMillisForTask(task,now))
        assertTrue(task.toggleCompletion(now).isDone(today))
    }
    @Test fun repeatsAdvanceAndResetSteps(){
        val task=TaskItem(title="Weekly",dueEpochDay=today,reminderEpochDay=today-1,scheduledHour=11,scheduledMinute=0,
            repeatRule="weekly",stepsData=TaskStep.encode(listOf(TaskStep("Step",true))),myDayEpochDay=today)
        val next=task.toggleCompletion(now)
        assertEquals(today+7,next.dueEpochDay)
        assertEquals(today+6,next.reminderEpochDay)
        assertFalse(next.isDone(today))
        assertFalse(next.steps().first().done)
        assertNull(next.myDayEpochDay)
    }
    @Test fun customIntervalSkipsOldOccurrences(){
        assertEquals(today+2,nextTaskOccurrence(today-10,today,"custom",4))
    }
    @Test fun weekendsAndCalendarRepeat(){
        val friday=LocalDate.of(2026,12,4).toEpochDay()
        assertEquals(friday+3,nextTaskOccurrence(friday,friday,"weekdays"))
        val jan31=LocalDate.of(2027,1,31).toEpochDay()
        assertEquals(LocalDate.of(2027,2,28).toEpochDay(),nextTaskOccurrence(jan31,jan31,"monthly"))
        assertEquals(LocalDate.of(2028,1,31).toEpochDay(),nextTaskOccurrence(jan31,jan31,"yearly"))
    }
    @Test fun habitStillKeepsDailyHistoryAndExpires(){
        val task=TaskItem(title="Habit",totalDays=3,startDateEpochDay=today)
        val done=task.toggleCompletion(now)
        assertTrue(done.isDone(today))
        assertFalse(done.isDone(today+1))
        assertTrue(done.isExpiredHabit(today+3))
        assertTrue(done.matchesTodoView("archived",today+3))
    }
    @Test fun smartViewsAndSearch(){
        val task=TaskItem(title="Buy milk",important=true,myDayEpochDay=today,listId=9,notes="#shopping",
            stepsData=TaskStep.encode(listOf(TaskStep("Check pantry"))))
        assertTrue(task.matchesTodoView("today",today))
        assertFalse(task.matchesTodoView("today",today+1))
        assertTrue(task.matchesTodoView("important",today))
        assertTrue(task.matchesTodoView("list:9",today,"pantry"))
        assertTrue(task.matchesTodoView("all",today,"#shopping"))
        assertFalse(task.matchesTodoView("list:8",today))
    }
    @Test fun stepEncodingHandlesUnicodeAndSeparators(){
        val steps=listOf(TaskStep("مرحله: اول\nخط دوم",true),TaskStep("Buy: milk"))
        assertEquals(steps,TaskStep.decode(TaskStep.encode(steps)))
    }
    @Test fun reminderLockRespectsDateAndTime(){
        val task=TaskItem(title="Locked",scheduledHour=9,scheduledMinute=0,reminderEpochDay=today+1,lockBeforeTime=true)
        assertFalse(task.canToggleCompletion(now))
        assertTrue(task.canToggleCompletion(now.plusDays(1)))
    }
}
