package com.webtoapk.app

import android.content.Context
import android.net.Uri

/**
 * كل الإعدادات بتتولد وقت البناء في res/values/config.xml
 * (شوف app/build.gradle.kts). مفيش حاجة مكتوبة بالكود هنا.
 */
object AppConfig {

    fun startUrl(context: Context): String = context.getString(R.string.config_start_url)

    /** النطاقات اللي مسموح تفتح جوّه التطبيق. أي نطاق تاني بيروح لتطبيق الجهاز. */
    fun internalHosts(context: Context): List<String> {
        val list = mutableListOf<String>()
        val startHost = try {
            Uri.parse(startUrl(context)).host
        } catch (e: Exception) {
            null
        }
        if (!startHost.isNullOrBlank()) list.add(startHost.lowercase())

        context.getString(R.string.config_internal_hosts)
            .split(",")
            .map { it.trim().lowercase() }
            .filter { it.isNotEmpty() }
            .forEach { if (!list.contains(it)) list.add(it) }

        return list
    }

    fun featureExternal(context: Context): Boolean =
        context.resources.getBoolean(R.bool.config_enable_external)

    fun featureDownloads(context: Context): Boolean =
        context.resources.getBoolean(R.bool.config_enable_downloads)

    fun featureFileChooser(context: Context): Boolean =
        context.resources.getBoolean(R.bool.config_enable_file_chooser)

    fun featureShare(context: Context): Boolean =
        context.resources.getBoolean(R.bool.config_enable_share)

    fun featureBack(context: Context): Boolean =
        context.resources.getBoolean(R.bool.config_enable_back)
}
