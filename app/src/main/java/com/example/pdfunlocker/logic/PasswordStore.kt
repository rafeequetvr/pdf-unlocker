package com.example.pdfunlocker.logic

import android.content.Context
import org.json.JSONArray

object PasswordStore {
    private const val PREF_NAME = "pdf_unlocker_local_prefs"
    private const val KEY_PASSWORDS = "saved_passwords_json"
    private const val KEY_AUTO_SAVE = "auto_save_downloads"
    private const val KEY_AUTO_TRY = "auto_try_enabled"

    fun getPasswords(context: Context): List<String> {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PASSWORDS, "[]") ?: "[]"
        val list = mutableListOf<String>()
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.optString(i)
                if (item.isNotEmpty()) list.add(item)
            }
        } catch (_: Exception) {
        }
        return list
    }

    fun addPassword(context: Context, password: String): List<String> {
        val clean = password.trim()
        if (clean.isEmpty()) return getPasswords(context)
        val current = getPasswords(context).toMutableList()
        if (!current.contains(clean)) {
            current.add(0, clean)
            saveList(context, current)
        }
        return current
    }

    fun removePassword(context: Context, password: String): List<String> {
        val current = getPasswords(context).toMutableList()
        current.remove(password)
        saveList(context, current)
        return current
    }

    private fun saveList(context: Context, list: List<String>) {
        val array = JSONArray()
        list.forEach { array.put(it) }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PASSWORDS, array.toString())
            .apply()
    }

    fun isAutoSaveEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_SAVE, true)
    }

    fun setAutoSaveEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_SAVE, enabled)
            .apply()
    }

    fun isAutoTryEnabled(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_AUTO_TRY, false)
    }

    fun setAutoTryEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_TRY, enabled)
            .apply()
    }
}
