package com.myplayer.app.data.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Snapshot of credentials and profile metadata needed to restore or switch between signed-in accounts.
 */
data class SavedAccount(
    val cookie: String,
    val visitorData: String = "",
    val dataSyncId: String = "",
    val name: String = "",
    val email: String = "",
    val avatar: String = "",
    val handle: String = "",
) {
    /**
     * Stable identifier allowing two brand channels under the same Google email to coexist
     * while deduplicating repeated saves of the same channel.
     */
    val key: String
        get() = "$email|${dataSyncId.substringBefore("||")}|$name"
}

/**
 * Persists multiple saved accounts as `org.json` inside `SharedPreferences("myplayer_saved_accounts")`.
 */
object SavedAccountsStore {
    const val PREFS_NAME = "myplayer_saved_accounts"
    private const val KEY_ACCOUNTS = "accounts"
    private const val KEY_ACTIVE_ACCOUNT = "active_account_key"

    private val lock = Any()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** Returns all saved accounts in insertion order. */
    fun getAll(context: Context): List<SavedAccount> = synchronized(lock) {
        parse(prefs(context).getString(KEY_ACCOUNTS, null))
    }

    /** Returns the currently selected active account key, if any. */
    fun getActiveKey(context: Context): String? = synchronized(lock) {
        prefs(context).getString(KEY_ACTIVE_ACCOUNT, null)?.takeIf { it.isNotBlank() }
    }

    /** Returns the currently active [SavedAccount], or null if unset or missing. */
    fun getActive(context: Context): SavedAccount? = synchronized(lock) {
        val activeKey = prefs(context).getString(KEY_ACTIVE_ACCOUNT, null)?.takeIf { it.isNotBlank() }
            ?: return@synchronized null
        parse(prefs(context).getString(KEY_ACCOUNTS, null)).firstOrNull { it.key == activeKey }
    }

    /**
     * Adds [account] or updates the matching entry (by [SavedAccount.key]).
     * Existing [SavedAccount.avatar] is preserved if the updated record omits it.
     */
    fun saveOrUpdate(context: Context, account: SavedAccount): List<SavedAccount> = synchronized(lock) {
        val current = parse(prefs(context).getString(KEY_ACCOUNTS, null))
        val existing = current.firstOrNull { it.key == account.key }
        val merged = if (account.avatar.isBlank() && existing != null && existing.avatar.isNotBlank()) {
            account.copy(avatar = existing.avatar)
        } else {
            account
        }
        val updated = current.filterNot { it.key == merged.key } + merged
        prefs(context).edit()
            .putString(KEY_ACCOUNTS, serialize(updated))
            .apply()
        updated
    }

    /** Stores [accountKey] as the active account (or clears it when null/blank). */
    fun setActive(context: Context, accountKey: String?) = synchronized(lock) {
        val editor = prefs(context).edit()
        if (accountKey.isNullOrBlank()) {
            editor.remove(KEY_ACTIVE_ACCOUNT)
        } else {
            editor.putString(KEY_ACTIVE_ACCOUNT, accountKey)
        }
        editor.apply()
    }

    /** Removes the account matching [accountKey] and clears the active pointer if it matches. */
    fun remove(context: Context, accountKey: String): List<SavedAccount> = synchronized(lock) {
        val sp = prefs(context)
        val updated = parse(sp.getString(KEY_ACCOUNTS, null)).filterNot { it.key == accountKey }
        val editor = sp.edit().putString(KEY_ACCOUNTS, serialize(updated))
        if (sp.getString(KEY_ACTIVE_ACCOUNT, null) == accountKey) {
            editor.remove(KEY_ACTIVE_ACCOUNT)
        }
        editor.apply()
        updated
    }

    /** Removes [account] from storage. */
    fun remove(context: Context, account: SavedAccount): List<SavedAccount> =
        remove(context, account.key)

    /** Replaces the entire saved account list atomically. */
    fun replaceAll(context: Context, accounts: List<SavedAccount>) = synchronized(lock) {
        val sp = prefs(context)
        val activeKey = sp.getString(KEY_ACTIVE_ACCOUNT, null)
        val editor = sp.edit().putString(KEY_ACCOUNTS, serialize(accounts))
        if (activeKey != null && accounts.none { it.key == activeKey }) {
            editor.remove(KEY_ACTIVE_ACCOUNT)
        }
        editor.apply()
    }

    /** Clears all saved accounts and the active selection. */
    fun clear(context: Context) = synchronized(lock) {
        prefs(context).edit()
            .remove(KEY_ACCOUNTS)
            .remove(KEY_ACTIVE_ACCOUNT)
            .apply()
    }

    /** Returns true if [cookie] contains a non-blank `SAPISID` auth cookie. */
    fun hasSapisid(cookie: String): Boolean =
        cookie.split(';').any { part ->
            val eq = part.indexOf('=')
            if (eq <= 0) {
                false
            } else {
                part.substring(0, eq).trim() == "SAPISID" && part.substring(eq + 1).isNotBlank()
            }
        }

    internal fun parse(raw: String?): List<SavedAccount> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList(array.length()) {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val cookie = item.optString("cookie")
                    if (cookie.isBlank()) continue
                    add(
                        SavedAccount(
                            cookie = cookie,
                            visitorData = item.optString("visitorData"),
                            dataSyncId = item.optString("dataSyncId"),
                            name = item.optString("name"),
                            email = item.optString("email"),
                            avatar = item.optString("avatar"),
                            handle = item.optString("handle"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun serialize(accounts: List<SavedAccount>): String {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject()
                    .put("cookie", account.cookie)
                    .put("visitorData", account.visitorData)
                    .put("dataSyncId", account.dataSyncId)
                    .put("name", account.name)
                    .put("email", account.email)
                    .put("avatar", account.avatar)
                    .put("handle", account.handle)
            )
        }
        return array.toString()
    }
}
