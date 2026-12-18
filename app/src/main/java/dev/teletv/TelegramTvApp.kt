package dev.teletv

import android.app.Application

/**
 * One TDLib owner per Android process.
 *
 * MainActivity and its ViewModel can be recreated when Android TV returns from Home.
 * The native TDLib client must not be recreated with them while the same database is open.
 * Переключение аккаунтов выполняет сам [Td]: он закрывает клиент и открывает базу другого аккаунта.
 */
class TelegramTvApp : Application() {
    val secrets: Secrets by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        Secrets(applicationContext)
    }

    val accounts: AccountStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AccountStore(applicationContext)
    }

    val td: Td by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        Td(applicationContext, secrets, accounts)
    }
}
