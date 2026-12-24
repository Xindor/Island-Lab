package studio.evk.islandlab

private val idleWork=Regex("""(?<![\p{L}\d])(idle|completed|finished|cancelled|canceled|failed|ready|disconnected|stopped|not running|waiting for|заверш[а-яё]*|выполнено|отменено|ожидает|готово|остановлено)(?![\p{L}\d])""")
private val working=Regex("""(?<![\p{L}\d])(working|running|thinking|processing|in progress|executing|generating|coding|выполняется|выполняет|в работе|работает|думает|обрабатывает|генерирует|пишет код|ид[её]т работа)(?![\p{L}\d])""")
private val futureAlarm=Regex("""upcoming|next alarm|snoozed|missed|in \d+|предстоящ|следующ|отложен|пропущ|через \d+""")
private val ring=Regex("""ringing|firing|звонит|сработал|сигнал будильника""")

fun activeCodex(text:String,live:Boolean,progress:Boolean):Boolean {
    val value=text.lowercase()
    if(idleWork.containsMatchIn(value)) return false
    if(working.containsMatchIn(value)) return true
    if(listOf("remote","connected","подключ","соединен","удалён","удален").any { it in value }) return false
    return live || progress
}

fun ringingAlarm(text:String,actions:String,fullScreen:Boolean):Boolean {
    val value=text.lowercase()
    if(futureAlarm.containsMatchIn(value)) return false
    val buttons=actions.lowercase()
    return fullScreen || ring.containsMatchIn(value) || "snooze" in buttons || "отложить" in buttons
}

fun reportedWatts(microAmps:Int,microVolts:Int):Int =
    if(microAmps<=0 || microVolts<=0) 0 else
        ((microAmps.toLong()*microVolts+500_000_000_000L)/1_000_000_000_000L).toInt().takeIf { it in 1..500 } ?: 0
fun isCalendarSource(pkg:String, channel:String):Boolean {
    val name=pkg.lowercase()
    return name.split('.').any { it=="calendar" || it=="calendar2" || it=="calendars" } ||
        name in setOf("com.microsoft.office.outlook","com.google.android.gm","com.android.email") &&
            "calendar" in channel.lowercase()
}
