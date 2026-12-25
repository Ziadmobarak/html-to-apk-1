package com.webtoapk.app

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.WebSettings
import android.widget.Toast
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/**
 * التحميل: بيجيب الاسم الحقيقي من Content-Disposition (زي ما درايف بيعمل)،
 * ولو مش موجود من آخر جزء في اللينك، ولو مش موجود اسم افتراضي.
 * وبيضمن امتداد صح من نوع الملف. مفيش `downloadfile.bin` تاني.
 */
object DownloadHandler {

    private const val DEFAULT_NAME = "download"
    private const val TIMEOUT_MS = 12_000

    private data class Info(val name: String, val mime: String, val cookie: String?)

    fun start(
        activity: Activity,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        Thread {
            val info = resolve(activity, url, userAgent, contentDisposition, mimeType)
            activity.runOnUiThread { enqueue(activity, url, userAgent, info) }
        }.start()
    }

    private fun resolve(
        activity: Activity,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ): Info {
        var disposition = contentDisposition
        var mime = mimeType
        var cookie = CookieManager.getInstance().getCookie(url)

        try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.instanceFollowRedirects = true
            conn.requestMethod = "HEAD"
            conn.setRequestProperty("User-Agent", userAgent ?: WebSettings.getDefaultUserAgent(activity))
            if (!cookie.isNullOrEmpty()) conn.setRequestProperty("Cookie", cookie)
            conn.connect()
            val code = conn.responseCode
            if (code in 200..399) {
                if (disposition.isNullOrBlank()) {
                    disposition = conn.getHeaderField("Content-Disposition")
                }
                val ct = conn.getHeaderField("Content-Type")
                if (!ct.isNullOrBlank() && (mime.isNullOrBlank() || isGeneric(mime))) {
                    mime = ct.substringBefore(";").trim()
                }
                val setCookie = conn.getHeaderField("Set-Cookie")
                if (cookie.isNullOrEmpty() && !setCookie.isNullOrBlank()) cookie = setCookie
            }
            conn.disconnect()
        } catch (e: Exception) {
            // مفيش إنترنت أو السيرفر رفض HEAD: نكمل باللي معانا
        }

        if (isGeneric(mime) && isDrive(url)) {
            mime = "application/pdf"
        }

        var name = nameFromDisposition(disposition)
            ?: nameFromUrl(url)
            ?: DEFAULT_NAME

        name = sanitize(name)
        name = fixExtension(name, mime)

        return Info(name, mime ?: "application/octet-stream", cookie)
    }

    private fun isGeneric(mime: String?): Boolean =
        mime.isNullOrBlank() ||
            mime.equals("application/octet-stream", true) ||
            mime.equals("binary/octet-stream", true) ||
            mime.equals("application/force-download", true)

    private fun isDrive(url: String): Boolean {
        val u = url.lowercase()
        return u.contains("drive.google.com") || u.contains("drive.usercontent.google.com") ||
            u.contains("docs.google.com")
    }

    private fun nameFromDisposition(cd: String?): String? {
        if (cd.isNullOrBlank()) return null

        val star = Regex("filename\\*\\s*=\\s*([^;]+)", RegexOption.IGNORE_CASE).find(cd)
        if (star != null) {
            var value = star.groupValues[1].trim().trim('"')
            val idx = value.indexOf("''")
            if (idx >= 0) value = value.substring(idx + 2)
            value = decode(value)
            if (value.isNotBlank()) return value
        }

        val plain = Regex("filename\\s*=\\s*(\"([^\"]*)\"|([^;]+))", RegexOption.IGNORE_CASE).find(cd)
        if (plain != null) {
            val value = plain.groupValues[2].ifBlank { plain.groupValues[3] }.trim()
            if (value.isNotBlank()) return decode(value)
        }

        return null
    }

    private fun nameFromUrl(url: String): String? {
        val last = try {
            Uri.parse(url).lastPathSegment
        } catch (e: Exception) {
            null
        } ?: return null
        val decoded = decode(last)
        return decoded.takeIf { it.isNotBlank() && !it.equals("download", true) }
    }

    private fun decode(value: String): String = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (e: Exception) {
        value
    }

    private fun sanitize(name: String): String {
        var out = name.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), "_").trim().trim('.')
        if (out.isBlank()) out = DEFAULT_NAME
        if (out.length > 120) {
            val dot = out.lastIndexOf('.')
            out = if (dot > 0 && out.length - dot <= 10) {
                out.substring(0, 110) + out.substring(dot)
            } else {
                out.substring(0, 120)
            }
        }
        return out
    }

    private fun fixExtension(name: String, mime: String?): String {
        val ext = if (mime.isNullOrBlank()) null
        else MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)

        val dot = name.lastIndexOf('.')
        val hasExt = dot > 0 && dot < name.length - 1

        if (!hasExt) {
            return if (ext.isNullOrBlank()) name else "$name.$ext"
        }

        val current = name.substring(dot + 1).lowercase()
        if (!ext.isNullOrBlank() && (current == "bin" || current == "php" || current.length > 5)) {
            return name.substring(0, dot + 1) + ext
        }
        return name
    }

    private fun uniqueName(dir: File?, name: String): String {
        if (dir == null) return name
        var candidate = File(dir, name)
        if (!candidate.exists()) return name

        val dot = name.lastIndexOf('.')
        val base = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        var i = 1
        while (i < 500) {
            val next = "$base ($i)$ext"
            candidate = File(dir, next)
            if (!candidate.exists()) return next
            i++
        }
        return name
    }

    private fun enqueue(activity: Activity, url: String, userAgent: String?, info: Info) {
        try {
            val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            val fileName = uniqueName(downloads, info.name)

            val request = DownloadManager.Request(Uri.parse(url))
            request.setMimeType(info.mime)
            request.addRequestHeader("User-Agent", userAgent ?: WebSettings.getDefaultUserAgent(activity))
            if (!info.cookie.isNullOrEmpty()) request.addRequestHeader("Cookie", info.cookie)
            request.setTitle(fileName)
            request.setDescription(activity.getString(R.string.app_name))
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            request.setAllowedOverMetered(true)
            request.setAllowedOverRoaming(true)
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)

            val manager = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            manager.enqueue(request)
        } catch (e: Exception) {
            Toast.makeText(activity, R.string.download_failed, Toast.LENGTH_LONG).show()
        }
    }
}
