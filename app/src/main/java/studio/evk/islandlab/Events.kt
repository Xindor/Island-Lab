package studio.evk.islandlab

enum class EventButton { ANSWER, DECLINE, END, STOP, PAUSE, RESUME, CANCEL }

fun eventButton(kind:Kind,label:String):EventButton? {
    val s=label.lowercase().trim().trimEnd('.', '…')
    return when(kind) {
        Kind.CALL -> when(s) {
            "принять", "принять вызов","ответить","ответить на звонок","answer","accept","прийняти","відповісти" -> EventButton.ANSWER
            "отклонить","отклонить вызов","сбросить","decline","reject","відхилити" -> EventButton.DECLINE
            "завершить","завершить вызов","завершить звонок","завершить разговор","положить трубку","hang up","end call","end","завершити" -> EventButton.END
            else -> null
        }
        Kind.RECORD -> when(s) {
            "стоп","остановить","остановить запись","остановить запись экрана","завершить запись","stop","stop recording","зупинити" -> EventButton.STOP
            else -> null
        }
        Kind.DOWNLOAD -> when(s) {
            "пауза","приостановить","pause" -> EventButton.PAUSE
            "продолжить","возобновить","resume" -> EventButton.RESUME
            "отмена","отменить","cancel" -> EventButton.CANCEL
            else -> null
        }
        else -> null
    }
}

fun isIncoming(type:Int,buttons:List<String>,title:String):Boolean {
    if(type in 1..3) return type!=2
    return buttons.any { eventButton(Kind.CALL,it)==EventButton.ANSWER } ||
        listOf("incoming call","входящий","вхідний").any { it in title.lowercase() }
}

fun Options.animationMs(key:String,kind:Kind?):Int {
    val base=when(key) {
        "in" -> inMs
        "out" -> outMs
        else -> when(kind) {
            Kind.POWER,Kind.SILENT,Kind.TORCH -> 0
            Kind.MUSIC -> minOf(90,waitMs)
            else -> waitMs
        }
    }
    return if(kind==null) base else i("$key."+kind.name,base).coerceIn(0,5000)
}

data class ChargeHint(val profile:Int,val priority:Int,val reason:String)

fun chargeHint(maxWatts:Int,androidWatts:Int,speed:Int):ChargeHint? {
    fun byPower(watts:Int)=when {
        watts>=90 -> 3
        watts>=18 -> 2
        else -> 1
    }
    return when {
        maxWatts in 1..500 -> ChargeHint(byPower(maxWatts),4,tr(R.string.lab_max_w, maxWatts))
        speed>=3 && speed<=5 -> ChargeHint(3,3,tr(R.string.lab_turbo_type, speed))
        androidWatts in 90..500 -> ChargeHint(3,3,tr(R.string.lab_android_w, androidWatts))
        speed in 1..2 -> ChargeHint(2,2,tr(R.string.lab_fast_type, speed))
        androidWatts in 1..500 -> ChargeHint(byPower(androidWatts),1,tr(R.string.lab_android_w, androidWatts))
        else -> null
    }
}
fun betterCharge(old:ChargeHint?,next:ChargeHint?):ChargeHint? =
    if(next!=null && (old==null || next.priority>old.priority ||
        next.priority==old.priority && next.profile>old.profile)) next else old

fun Options.durationFor(hint:ChargeHint?):Int {
    val mode=if(chargeMode!=0) chargeMode else hint?.profile ?: i("chargeFallback",1)
    return when(mode) { 3 -> maxMs; 2 -> fastMs; else -> chargeMs }
}
