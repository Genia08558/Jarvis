package com.jarvis.assistant

/** Мгновенные ответы на частые фразы, без модели. */
object Quick {
    private val NAME = Regex("^(?:джарвис|альтрон|ультрон)\\s+")
    private val TABLE = listOf(
        "(привет|здравствуй|здравствуйте|хай|здорово)( как дела)?" to listOf("Приветствую, %s. Я весь внимание.", "Здравствуйте, %s. Чем могу служить?"),
        "(как дела|как ты|как жизнь|как настроение)" to listOf("Отлично, %s. Чем помочь?", "Все системы в норме. А у вас?"),
        "(спасибо|благодарю|спс)( большое)?" to listOf("К вашим услугам, %s.", "Рад быть полезным."),
        "(ты тут|ты здесь|ты меня слышишь|слышишь меня)" to listOf("Разумеется, %s. Слушаю вас."),
        "(кто ты|как тебя зовут)" to listOf("Я ваш помощник, %s."),
        "(что ты умеешь|что ты можешь)" to listOf("Открываю приложения, звоню, управляю экраном, монтирую ролики и отвечаю на вопросы."),
        "доброе утро" to listOf("Доброе утро, %s."),
        "добрый (день|вечер)" to listOf("Добрый %1, %s."),
        "(спокойной ночи|доброй ночи)" to listOf("Спокойной ночи, %s."),
        "(пока|до свидания)" to listOf("До связи, %s.")
    ).map { Regex(it.first) to it.second }

    fun answer(q: String, name: String): String? {
        val t = q.lowercase().replace(Regex("[?!.,]"), " ").replace(Regex("\\s+"), " ").trim().replace(NAME, "")
        for ((re, list) in TABLE) {
            val m = re.matchEntire(t) ?: continue
            return list.random().replace("%1", m.groupValues.getOrElse(1) { "" }).replace("%s", name)
        }
        return null
    }
}
