package com.example.halopathar

import java.util.*

enum class AppLanguage(val locale: Locale) {
    ENGLISH(Locale.US),
    HINDI(Locale("hi", "IN")),
    TAMIL(Locale("ta", "IN")),
    TELUGU(Locale("te", "IN"))
}
