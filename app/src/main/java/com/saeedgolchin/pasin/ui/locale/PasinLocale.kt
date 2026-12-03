package com.saeedgolchin.pasin.ui.locale

import android.content.Context
import android.content.SharedPreferences

enum class AppLanguage(val code: String) {
    EN("en"),
    FA("fa");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            if (code == "fa") FA else EN
    }
}

enum class AppThemeMode(val code: String) {
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            if (code == "dark") DARK else LIGHT
    }
}

class PasinPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("pasin_prefs", Context.MODE_PRIVATE)

    fun getLanguage(): AppLanguage =
        AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, AppLanguage.EN.code))

    fun setLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.code).apply()
    }

    fun getThemeMode(): AppThemeMode =
        AppThemeMode.fromCode(prefs.getString(KEY_THEME_MODE, AppThemeMode.LIGHT.code))

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.code).apply()
    }

    fun getDefaultSound():String=prefs.getString("default_alarm_sound",null)
        ?.takeUnless{it.isBlank()||it==com.saeedgolchin.pasin.alarm.AlarmSounds.SILENT||it==com.saeedgolchin.pasin.alarm.AlarmSounds.RANDOM}
        ?:com.saeedgolchin.pasin.alarm.AlarmSounds.DEFAULT
    fun setDefaultSound(sound:String) {
        if(sound!=com.saeedgolchin.pasin.alarm.AlarmSounds.SILENT&&sound!=com.saeedgolchin.pasin.alarm.AlarmSounds.RANDOM)
            prefs.edit().putString("default_alarm_sound",sound).apply()
    }

    fun getVolumeKeyAction(): String = prefs.getString("volume_key_action", "none") ?: "none"
    fun setVolumeKeyAction(value: String) { prefs.edit().putString("volume_key_action", value).apply() }

    fun get24Hour(): Boolean = prefs.getBoolean("24_hour", true)

    fun set24Hour(value: Boolean) { prefs.edit().putBoolean("24_hour", value).apply() }

    companion object {
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME_MODE = "theme_mode"
    }
}

data class PasinStrings(
    val appName: String,
    val tabAlarms: String,
    val tabTasks: String,
    val testRing: String,
    val nextAlarmPrefix: String,
    val exactAlarmWarning: String,
    val addContentDesc: String,
    val emptyAlarmsTitle: String,
    val emptyAlarmsSubtitle: String,
    val emptyTasksTitle: String,
    val emptyTasksSubtitle: String,
    val onceLabel: String,
    val everyDayLabel: String,
    val autoDeleteBadge: String,
    val deleteDesc: String,
    val dayOfTotalFormat: (Int, Int, Int) -> String,
    val todayTaskBadge: String,
    val scheduledTimePrefix: String,
    val lockedBeforeTimeBadge: String,
    val completedDesc: String,
    val lockedDesc: String,
    val newAlarmTitle: String,
    val alarmLabelHint: String,
    val autoDeleteSwitch: String,
    val saveAlarmButton: String,
    val newTaskTitle: String,
    val taskTitleHint: String,
    val durationLabel: String,
    val durationToday: String,
    val duration40Days: String,
    val durationCustom: String,
    val customDaysHint: String,
    val scheduleDailyTimeSwitch: String,
    val scheduledTimeRowPrefix: String,
    val changeTimeAction: String,
    val closePickerAction: String,
    val lockBeforeTimeSwitch: String,
    val saveTaskButton: String,
    val defaultAlarmTitle: String,
    val defaultTestAlarmTitle: String,
    val ringKindAlarm: String,
    val ringKindTask: String,
    val setTimePrefix: String,
    val slideToStop: String,
    val releaseToStop: String,
    val snoozeFormat: (Int) -> String,
    val channelName: String,
    val channelDesc: String,
    val reminderReachedText: String,
    val remainingLessThanMinute: String,
    val remainingMinutesOnly: (Long) -> String,
    val remainingHoursOnly: (Long) -> String,
    val remainingHoursAndMinutes: (Long, Long) -> String,
    val dayNames: Map<Int, String>,
    val dayShortLabels: List<Pair<Int, String>>
)

fun stringsFor(language: AppLanguage): PasinStrings = when (language) {
    AppLanguage.EN -> PasinStrings(
        appName = "Pasin",
        tabAlarms = "Alarms",
        tabTasks = "Tasks",
        testRing = "Test Ring",
        nextAlarmPrefix = "Next alarm",
        exactAlarmWarning = "Enable exact alarm permission for reliable ringing (tap)",
        addContentDesc = "Add",
        emptyAlarmsTitle = "No alarms yet",
        emptyAlarmsSubtitle = "Tap + to add a minimal alarm",
        emptyTasksTitle = "No tasks or challenges yet",
        emptyTasksSubtitle = "Create a daily task or 40-day challenge with a time",
        onceLabel = "Once",
        everyDayLabel = "Every day",
        autoDeleteBadge = "Auto-delete",
        deleteDesc = "Delete",
        dayOfTotalFormat = { cur, total, done -> "Day $cur of $total ($done done)" },
        todayTaskBadge = "Today's task",
        scheduledTimePrefix = "At",
        lockedBeforeTimeBadge = "Locked until scheduled time",
        completedDesc = "Completed",
        lockedDesc = "Locked",
        newAlarmTitle = "New Alarm",
        alarmLabelHint = "Label (optional)",
        autoDeleteSwitch = "Auto-delete after ringing",
        saveAlarmButton = "Save Alarm",
        newTaskTitle = "New Task or Challenge",
        taskTitleHint = "Task or daily habit title",
        durationLabel = "Duration",
        durationToday = "Today",
        duration40Days = "40 Days",
        durationCustom = "Custom",
        customDaysHint = "Number of days",
        scheduleDailyTimeSwitch = "Set daily time & alarm",
        scheduledTimeRowPrefix = "Scheduled time",
        changeTimeAction = "Change",
        closePickerAction = "Close",
        lockBeforeTimeSwitch = "Lock check-in before scheduled time",
        saveTaskButton = "Save Task",
        defaultAlarmTitle = "Alarm",
        defaultTestAlarmTitle = "Pasin Ring Test",
        ringKindAlarm = "Alarm",
        ringKindTask = "Task Reminder",
        setTimePrefix = "Scheduled",
        slideToStop = "Slide to turn off →",
        releaseToStop = "Release to turn off",
        snoozeFormat = { mins -> "Snooze $mins min" },
        channelName = "Pasin Alarms",
        channelDesc = "Alarm ring and task reminder notifications",
        reminderReachedText = "Reminder time reached",
        remainingLessThanMinute = "In less than a minute",
        remainingMinutesOnly = { m -> "In $m min" },
        remainingHoursOnly = { h -> "In ${h}h" },
        remainingHoursAndMinutes = { h, m -> "In ${h}h ${m}m" },
        dayNames = mapOf(
            1 to "Sat",
            2 to "Sun",
            3 to "Mon",
            4 to "Tue",
            5 to "Wed",
            6 to "Thu",
            7 to "Fri"
        ),
        dayShortLabels = listOf(
            1 to "S",
            2 to "S",
            3 to "M",
            4 to "T",
            5 to "W",
            6 to "T",
            7 to "F"
        )
    )

    AppLanguage.FA -> PasinStrings(
        appName = "پاسین",
        tabAlarms = "آلارم",
        tabTasks = "تسک‌ها",
        testRing = "تست زنگ",
        nextAlarmPrefix = "آلارم بعدی",
        exactAlarmWarning = "برای زنگ دقیق، مجوز آلارم دقیق را فعال کنید (لمس کنید)",
        addContentDesc = "افزودن",
        emptyAlarmsTitle = "هیچ آلارمی ثبت نشده",
        emptyAlarmsSubtitle = "با دکمه + یک آلارم مینیمال اضافه کنید",
        emptyTasksTitle = "تسک یا چالشی ثبت نشده",
        emptyTasksSubtitle = "می‌توانید تسک روزانه یا چالش ۴۰ روزه با ساعت بسازید",
        onceLabel = "یک‌بار",
        everyDayLabel = "هر روز",
        autoDeleteBadge = "حذف خودکار",
        deleteDesc = "حذف",
        dayOfTotalFormat = { cur, total, done -> "روز $cur از $total ($done انجام)" },
        todayTaskBadge = "تسک امروز",
        scheduledTimePrefix = "ساعت",
        lockedBeforeTimeBadge = "قفل تا رسیدن به ساعت",
        completedDesc = "انجام‌شده",
        lockedDesc = "قفل",
        newAlarmTitle = "آلارم جدید",
        alarmLabelHint = "برچسب (اختیاری)",
        autoDeleteSwitch = "حذف خودکار پس از زنگ زدن",
        saveAlarmButton = "ذخیره آلارم",
        newTaskTitle = "تسک یا چالش جدید",
        taskTitleHint = "عنوان تسک یا عادت روزانه",
        durationLabel = "مدت دوره",
        durationToday = "امروز",
        duration40Days = "۴۰ روزه",
        durationCustom = "دلخواه",
        customDaysHint = "تعداد روز",
        scheduleDailyTimeSwitch = "تنظیم ساعت و زنگ روزانه",
        scheduledTimeRowPrefix = "ساعت مقرر",
        changeTimeAction = "تغییر ساعت",
        closePickerAction = "بستن",
        lockBeforeTimeSwitch = "قفل تیک زدن پیش از رسیدن به ساعت",
        saveTaskButton = "ذخیره تسک",
        defaultAlarmTitle = "آلارم",
        defaultTestAlarmTitle = "تست زنگ پاسین",
        ringKindAlarm = "آلارم",
        ringKindTask = "یادآور تسک",
        setTimePrefix = "ساعت تنظیم‌شده",
        slideToStop = "برای خاموش کردن بکشید →",
        releaseToStop = "رها کنید تا خاموش شود",
        snoozeFormat = { mins -> "اسنوز $mins دقیقه" },
        channelName = "آلارم پاسین",
        channelDesc = "اعلان زنگ آلارم و یادآور تسک‌ها",
        reminderReachedText = "زمان یادآوری رسیده است",
        remainingLessThanMinute = "کمتر از یک دقیقه دیگر",
        remainingMinutesOnly = { m -> "$m دقیقه دیگر" },
        remainingHoursOnly = { h -> "$h ساعت دیگر" },
        remainingHoursAndMinutes = { h, m -> "$h ساعت و $m دقیقه دیگر" },
        dayNames = mapOf(
            1 to "شنبه",
            2 to "یکشنبه",
            3 to "دوشنبه",
            4 to "سه‌شنبه",
            5 to "چهارشنبه",
            6 to "پنجشنبه",
            7 to "جمعه"
        ),
        dayShortLabels = listOf(
            1 to "ش",
            2 to "ی",
            3 to "د",
            4 to "س",
            5 to "چ",
            6 to "پ",
            7 to "ج"
        )
    )
}
