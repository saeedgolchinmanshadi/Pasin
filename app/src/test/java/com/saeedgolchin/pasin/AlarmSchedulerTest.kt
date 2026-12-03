package com.saeedgolchin.pasin
import com.saeedgolchin.pasin.alarm.AlarmScheduler
import com.saeedgolchin.pasin.model.AlarmItem
import com.saeedgolchin.pasin.model.TaskItem
import org.junit.Test
import org.junit.Assert.*
import java.time.*

class AlarmSchedulerTest {
    private val now = LocalDateTime.of(2026, 12, 3, 10, 0)
    private fun epoch(date: LocalDateTime) = date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    @Test fun oneTimeToday() { assertEquals(epoch(now.withHour(11)), AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=11,minute=0),now)) }
    @Test fun oneTimeTomorrow() { assertEquals(epoch(now.plusDays(1).withHour(9)), AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=9,minute=0),now)) }
    @Test fun expiredDatedAlarm() { assertNull(AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=9,minute=0,dateEpochDay=now.toLocalDate().toEpochDay()),now)) }
    @Test fun nextWeekly() { assertEquals(epoch(now.plusDays(7).withHour(9)),AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=9,minute=0,repeatDaysCsv="6"),now)) }
    @Test fun skippedWeekly() { assertEquals(epoch(now.plusDays(7).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=11,minute=0,repeatDaysCsv="6",skipEpochDay=now.toLocalDate().toEpochDay()),now)) }
    @Test fun skippedTask() { val d=now.toLocalDate().toEpochDay(); assertEquals(epoch(now.plusDays(1).withHour(11)),AlarmScheduler.nextTriggerMillisForTask(TaskItem(title="test",startDateEpochDay=d,totalDays=3,scheduledHour=11,scheduledMinute=0,skippedDaysCsv=d.toString()),now)) }
    @Test fun pausedTask() { assertNull(AlarmScheduler.nextTriggerMillisForTask(TaskItem(title="test",startDateEpochDay=now.toLocalDate().toEpochDay(),scheduledHour=11,scheduledMinute=0,paused=true),now)) }
    @Test fun endedTask() { val t=TaskItem(title="test",startDateEpochDay=now.toLocalDate().minusDays(2).toEpochDay(),totalDays=2,scheduledHour=11,scheduledMinute=0); assertNull(AlarmScheduler.nextTriggerMillisForTask(t,now)); assertFalse(t.isActiveOn(now.toLocalDate().toEpochDay())) }
    @Test fun completedTask() { val d=now.toLocalDate().toEpochDay(); assertNull(AlarmScheduler.nextTriggerMillisForTask(TaskItem(title="test",startDateEpochDay=d,scheduledHour=11,scheduledMinute=0,completedDaysCsv=d.toString()),now)) }
    private fun session(count:Int,limit:Int,snooze:Int=5,id:Long=1) = com.saeedgolchin.pasin.alarm.RingSession("alarm",id,"test","10:00",snooze,null,true,true,100,5,count,limit)
    @Test fun snoozeLimitEnforced(){assertTrue(session(2,3).canSnooze);assertFalse(session(3,3).canSnooze)}
    @Test fun unlimitedSnooze(){assertTrue(session(100,-1).canSnooze)}
    @Test fun snoozeOff(){assertFalse(session(0,5,0).canSnooze)}
    @Test fun testRingCannotSnooze(){assertFalse(session(0,5,id=-1).canSnooze)}
    @Test fun sundayWorkday(){val n=LocalDateTime.of(2026,12,5,12,0);assertEquals(epoch(LocalDateTime.of(2026,12,6,9,0)),AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=9,minute=0,repeatDaysCsv="1,2,3,4,5"),n))}
    @Test fun weekendOnly(){val n=LocalDateTime.of(2026,12,7,9,0);assertEquals(epoch(LocalDateTime.of(2026,12,12,8,0)),AlarmScheduler.nextTriggerMillisForAlarm(AlarmItem(hour=8,minute=0,repeatDaysCsv="1,2"),n))}
    @Test fun oneTimeAlarmIsRetainedByDefault() {
        val a=AlarmItem(hour=7,minute=30,label="Wake up",enabled=false)
        assertFalse(a.autoDeleteOnce)
        assertFalse(a.shouldAutoDeleteAfterStop())
    }
    @Test fun oneTimeAlarmCanExplicitlyAutoDelete() {
        assertTrue(AlarmItem(hour=7,minute=30,enabled=false,autoDeleteOnce=true).shouldAutoDeleteAfterStop())
    }
    @Test fun repeatedAlarmNeverAutoDeletes() {
        assertFalse(AlarmItem(hour=7,minute=30,enabled=false,autoDeleteOnce=true,repeatDaysCsv="1,2").shouldAutoDeleteAfterStop())
    }
    @Test fun enabledAlarmNeverAutoDeletes() {
        assertFalse(AlarmItem(hour=7,minute=30,enabled=true,autoDeleteOnce=true).shouldAutoDeleteAfterStop())
    }
    @Test fun changingImplicitTomorrowAlarmMovesToToday() {
        val evening=LocalDateTime.of(2026,12,3,18,25)
        val old=AlarmItem(hour=18,minute=20,dateEpochDay=evening.toLocalDate().plusDays(1).toEpochDay())
        val edited=old.withEditedTime(18,30).prepareForScheduling(evening)
        assertEquals(epoch(evening.withMinute(30)),AlarmScheduler.nextTriggerMillisForAlarm(edited,evening))
    }
    @Test fun automaticDateRecomputedOnSave() {
        val old=AlarmItem(hour=11,minute=0,dateEpochDay=now.toLocalDate().plusDays(1).toEpochDay())
        assertEquals(now.toLocalDate().toEpochDay(),old.prepareForScheduling(now).dateEpochDay)
    }
    @Test fun explicitlySelectedTomorrowIsPreserved() {
        val date=now.toLocalDate().plusDays(1).toEpochDay()
        val alarm=AlarmItem(hour=9,minute=0,dateEpochDay=date,explicitDate=true)
        assertEquals(date,alarm.withEditedTime(11,30).prepareForScheduling(now).dateEpochDay)
    }
    @Test fun explicitPastDateIsRejected() {
        val alarm=AlarmItem(hour=9,minute=0,dateEpochDay=now.toLocalDate().toEpochDay(),explicitDate=true)
        assertNull(AlarmScheduler.nextTriggerMillisForAlarm(alarm.prepareForScheduling(now),now))
    }
    @Test fun passedAutomaticTimeMeansTomorrow() {
        val alarm=AlarmItem(hour=9,minute=0).prepareForScheduling(now)
        assertEquals(now.toLocalDate().plusDays(1).toEpochDay(),alarm.dateEpochDay)
    }
    @Test fun weeklyAlarmClearsExplicitDate() {
        val alarm=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2",dateEpochDay=now.toLocalDate().toEpochDay(),explicitDate=true).prepareForScheduling(now)
        assertNull(alarm.dateEpochDay)
        assertFalse(alarm.explicitDate)
    }
    @Test fun missedStoredAlarmDoesNotRollOverOnRestore() {
        val alarm=AlarmItem(hour=9,minute=0,dateEpochDay=now.toLocalDate().toEpochDay())
        assertNull(AlarmScheduler.nextTriggerMillisForAlarm(alarm,now))
    }
    @Test fun cycleEveryOtherDay() {
        val anchor=now.toLocalDate().toEpochDay()
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=anchor,cycleOnDays=1,cycleOffDays=1)
        assertEquals(epoch(now.withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
        assertEquals(epoch(now.plusDays(2).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now.plusDays(1)))
        assertTrue(a.isRepeating())
    }
    @Test fun shiftCycleTwoOnTwoOff() {
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=now.toLocalDate().toEpochDay(),cycleOnDays=2,cycleOffDays=2)
        assertEquals(epoch(now.plusDays(4).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now.plusDays(2)))
        assertEquals(epoch(now.plusDays(1).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now.plusDays(1)))
    }
    @Test fun futureAnchorOutsideNormalSearchWindow() {
        val date=now.toLocalDate().plusDays(900)
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=date.toEpochDay(),cycleOnDays=1,cycleOffDays=365)
        assertEquals(epoch(date.atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun cyclePreservesAnchorOnSave() {
        val day=now.toLocalDate().toEpochDay()
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=day,autoDeleteOnce=true,enabled=false)
        assertEquals(day,a.prepareForScheduling(now).repeatAnchorEpochDay)
        assertFalse(a.shouldAutoDeleteAfterStop())
    }
    @Test fun monthlyClampsToShorterMonth() {
        val a=AlarmItem(hour=8,minute=0,repeatMode="monthly",repeatAnchorEpochDay=LocalDate.of(2027,1,31).toEpochDay())
        assertEquals(epoch(LocalDateTime.of(2027,2,28,8,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,LocalDateTime.of(2027,2,1,0,0)))
        assertEquals(epoch(LocalDateTime.of(2027,3,31,8,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,LocalDateTime.of(2027,3,1,0,0)))
    }
    @Test fun monthlyLeapYear() {
        val a=AlarmItem(hour=8,minute=0,repeatMode="monthly",repeatAnchorEpochDay=LocalDate.of(2028,1,31).toEpochDay())
        assertEquals(epoch(LocalDateTime.of(2028,2,29,8,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,LocalDateTime.of(2028,2,1,0,0)))
    }
    @Test fun skipCycleOccurrence() {
        val day=now.toLocalDate().toEpochDay()
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=day,cycleOnDays=1,cycleOffDays=3,skipEpochDay=day)
        assertEquals(epoch(now.plusDays(4).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun nextOnlyEarlierAndConsumed() {
        val base=AlarmItem(hour=12,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        val edited=AlarmScheduler.withNextTime(base,11,0,now)!!
        assertEquals(12,edited.hour)
        assertEquals(epoch(now.withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(edited,now))
        val consumed=AlarmScheduler.consumeOccurrence(edited,epoch(now.withHour(11)))
        assertNull(consumed.overrideMinuteOfDay)
        assertEquals(epoch(now.plusDays(1).withHour(12)),AlarmScheduler.nextTriggerMillisForAlarm(consumed,now.withHour(11).plusSeconds(1)))
    }
    @Test fun nextOnlyLaterSuppressesOriginal() {
        val base=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        val edited=AlarmScheduler.withNextTime(base,13,0,now)!!
        assertEquals(epoch(now.withHour(13)),AlarmScheduler.nextTriggerMillisForAlarm(edited,now.withHour(12)))
        assertEquals(epoch(now.plusDays(1).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(edited,now.withHour(14)))
    }
    @Test fun nextOnlyCannotUsePastTime() {
        val base=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        assertNull(AlarmScheduler.withNextTime(base,9,0,now))
        assertNull(AlarmScheduler.withNextTime(AlarmItem(hour=11,minute=0),12,0,now))
    }
    @Test fun editingBaseTimeClearsOverrideButNoopPreserves() {
        val base=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        val edited=AlarmScheduler.withNextTime(base,12,0,now)!!
        assertEquals(720,edited.withEditedTime(11,0).overrideMinuteOfDay)
        assertNull(edited.withEditedTime(13,0).overrideMinuteOfDay)
    }
    @Test fun deliveredWeeklyCannotRingAgainSameDay() {
        val base=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        val delivered=AlarmScheduler.consumeOccurrence(base,epoch(now.withHour(11)))
        assertEquals(epoch(now.plusDays(1).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(delivered,now))
    }
    @Test fun changingDelayedOverrideAfterOriginalTimeStillUsesSameDate() {
        val base=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7")
        val edited=AlarmScheduler.withNextTime(base,13,0,now)!!
        val second=AlarmScheduler.withNextTime(edited,14,0,now.withHour(12))!!
        assertEquals(now.toLocalDate().toEpochDay(),second.overrideEpochDay)
        assertEquals(epoch(now.withHour(14)),AlarmScheduler.nextTriggerMillisForAlarm(second,now.withHour(12)))
    }
    @Test fun vacationResumesOnExactDate() {
        val day=now.toLocalDate().plusDays(7)
        val a=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7",pauseUntilEpochDay=day.toEpochDay())
        assertTrue(a.isPaused(now.toLocalDate().toEpochDay()))
        assertEquals(epoch(day.atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
        assertFalse(a.isPaused(day.toEpochDay()))
    }
    @Test fun vacationPreservesShiftPattern() {
        val day=now.toLocalDate()
        val a=AlarmItem(hour=11,minute=0,repeatMode="cycle",repeatAnchorEpochDay=day.toEpochDay(),cycleOnDays=2,cycleOffDays=2,pauseUntilEpochDay=day.plusDays(2).toEpochDay())
        assertEquals(epoch(day.plusDays(4).atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun exceptionDatesAndVacationTogether() {
        val day=now.toLocalDate()
        val a=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7",pauseUntilEpochDay=day.plusDays(2).toEpochDay(),
            exceptionDaysCsv=listOf(day.plusDays(2),day.plusDays(3)).joinToString(","){it.toEpochDay().toString()})
        assertEquals(epoch(day.plusDays(4).atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun oneTimeDuringVacationIsNotMoved() {
        val day=now.toLocalDate().plusDays(1)
        val a=AlarmItem(hour=11,minute=0,dateEpochDay=day.toEpochDay(),explicitDate=true,pauseUntilEpochDay=day.plusDays(1).toEpochDay())
        assertNull(AlarmScheduler.nextTriggerMillisForAlarm(a,now))
        assertEquals(epoch(day.atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a.copy(pauseUntilEpochDay=null),now))
        assertNull(AlarmScheduler.nextTriggerMillisForAlarm(a,day.plusDays(1).atStartOfDay()))
    }
    @Test fun oneTimeAfterVacationStillRings() {
        val day=now.toLocalDate().plusDays(3)
        val a=AlarmItem(hour=11,minute=0,dateEpochDay=day.toEpochDay(),explicitDate=true,pauseUntilEpochDay=day.toEpochDay())
        assertEquals(epoch(day.atTime(11,0)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun excludedWeeklyOccurrenceDoesNotChangeRule() {
        val day=now.toLocalDate()
        val a=AlarmItem(hour=11,minute=0,repeatDaysCsv="6",exceptionDaysCsv=day.toEpochDay().toString())
        assertEquals(epoch(now.plusDays(7).withHour(11)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
        assertEquals(setOf(6),a.repeatDays())
    }
    @Test fun duplicatePreservesSettingsButNotRuntimeState() {
        val a=AlarmItem(id=99,hour=7,minute=0,label="Work",alarmGroupId=5,repeatDaysCsv="1,2",enabled=false,
            pauseUntilEpochDay=now.toLocalDate().plusDays(7).toEpochDay(),skipEpochDay=now.toLocalDate().toEpochDay(),
            wakeCheck=true,stopMethod="math",randomSoundsCsv="pasin:classic,pasin:piano",soundUri="pasin:random")
        val b=a.duplicate()
        assertEquals(0L,b.id);assertEquals(5L,b.alarmGroupId);assertTrue(b.enabled)
        assertNull(b.pauseUntilEpochDay);assertNull(b.skipEpochDay);assertTrue(b.wakeCheck)
        assertEquals("math",b.stopMethod);assertEquals(2,b.randomSounds().size)
    }
    @Test fun seriesAcrossMidnightUsesCorrectDates() {
        val n=LocalDateTime.of(2026,12,3,23,50)
        val dates=com.saeedgolchin.pasin.ui.screens.seriesDates(23,58,3,5,n)
        assertEquals(listOf(n.withHour(23).withMinute(58),n.plusDays(1).withHour(0).withMinute(3),n.plusDays(1).withHour(0).withMinute(8)),dates)
    }
    @Test fun seriesPastFirstTimeStartsTomorrow() {
        val n=LocalDateTime.of(2026,12,3,23,59)
        val dates=com.saeedgolchin.pasin.ui.screens.seriesDates(23,58,3,5,n)
        assertEquals(n.toLocalDate().plusDays(1),dates.first().toLocalDate())
        assertEquals(n.toLocalDate().plusDays(2),dates.last().toLocalDate())
    }
    @Test fun dailySeriesCannotRingBeforeItsFirstDay() {
        val anchor=now.toLocalDate().plusDays(2)
        val a=AlarmItem(hour=0,minute=3,repeatDaysCsv="1,2,3,4,5,6,7",repeatAnchorEpochDay=anchor.toEpochDay())
        assertEquals(epoch(anchor.atTime(0,3)),AlarmScheduler.nextTriggerMillisForAlarm(a,now))
    }
    @Test fun randomSoundUsesSelectedOfflineSounds() {
        val valid=setOf("pasin:classic","pasin:piano")
        repeat(30) {
            assertTrue(com.saeedgolchin.pasin.alarm.AlarmSounds.choose("pasin:random",valid.toList()+"invalid") in valid)
        }
        assertEquals(com.saeedgolchin.pasin.alarm.AlarmSounds.DEFAULT,com.saeedgolchin.pasin.alarm.AlarmSounds.choose("pasin:random",emptyList()))
    }
    @Test fun wakeCheckDoesNotOverlapNextRegularOccurrence() {
        val a=AlarmItem(hour=11,minute=0,repeatDaysCsv="1,2,3,4,5,6,7",wakeCheck=true)
        assertTrue(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a,epoch(now.plusMinutes(6)),now))
        assertFalse(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a,epoch(now.plusHours(1)),now))
        assertFalse(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a.copy(wakeCheck=false),epoch(now.plusMinutes(6)),now))
    }
    @Test fun wakeCheckRespectsPauseAndExceptions() {
        val a=AlarmItem(hour=11,minute=0,wakeCheck=true,enabled=false)
        assertTrue(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a,epoch(now.plusMinutes(6)),now))
        assertFalse(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a.copy(pauseUntilEpochDay=now.toLocalDate().plusDays(1).toEpochDay()),epoch(now.plusMinutes(6)),now))
        assertFalse(com.saeedgolchin.pasin.alarm.WakeCheck.canPlan(a.copy(exceptionDaysCsv=now.toLocalDate().toEpochDay().toString()),epoch(now.plusMinutes(6)),now))
    }
}
