plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// ---------------------------------------------------------------------------
//  كل الإعدادات بتتغير من برّه (GitHub Actions) عن طريق -P، من غير تعديل كود.
//  مثال: ./gradlew assembleDebug -PappName="مكتبتي" -PstartUrl=https://example.com
// ---------------------------------------------------------------------------

// القيم بتيجي من ملف build-config.properties (UTF-8) اللي بيولده scripts/configure.sh.
// ولو حد حب يعدل من سطر الأوامر، -P بياخد الأولوية.
val inputsFile = rootProject.file("build-config.properties")
val fileInputs = mutableMapOf<String, String>()
if (inputsFile.exists()) {
    inputsFile.readLines(Charsets.UTF_8).forEach { line ->
        val t = line.trim()
        if (t.isNotEmpty() && !t.startsWith("#")) {
            val i = t.indexOf('=')
            if (i > 0) fileInputs[t.substring(0, i).trim()] = t.substring(i + 1).trim()
        }
    }
}

fun raw(name: String, def: String): String {
    val fromArg = (findProperty(name) as String?)?.takeIf { it.isNotBlank() }
    if (fromArg != null) return fromArg
    return fileInputs[name]?.takeIf { it.isNotBlank() } ?: def
}

fun flag(name: String, def: Boolean): Boolean {
    val v = raw(name, if (def) "true" else "false").trim()
    return v.equals("true", true) || v == "1" || v.equals("yes", true)
}

fun color(name: String, def: String): String {
    var c = raw(name, def).trim().removePrefix("#")
    if (c.length == 3) c = c.map { "$it$it" }.joinToString("")
    if (!c.matches(Regex("[0-9a-fA-F]{6}"))) c = def.removePrefix("#")
    return "#${c.uppercase()}"
}

// aapt2 بيحتاج هروب للحروف الخاصة جوه الـ string resources
fun str(s: String): String {
    var v = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "\\\"")
        .replace("'", "\\'")
    if (v.startsWith("@") || v.startsWith("?")) v = "\\$v"
    return v
}

fun isLight(hex: String): Boolean {
    val c = hex.removePrefix("#")
    val r = c.substring(0, 2).toInt(16) / 255.0
    val g = c.substring(2, 4).toInt(16) / 255.0
    val b = c.substring(4, 6).toInt(16) / 255.0
    return (0.299 * r + 0.587 * g + 0.114 * b) > 0.62
}

val appName       = raw("appName", "تطبيقي")
val startUrl      = raw("startUrl", "https://example.com")
val internalHosts = raw("internalHosts", "")
val themeColor    = color("themeColor", "#1565C0")
val splashColor   = color("splashColor", themeColor)
val splashText    = if (isLight(splashColor)) "#111111" else "#FFFFFF"
val verName       = raw("versionName", "1.0")
val verCode       = raw("versionCode", "1").toIntOrNull() ?: 1
val appId         = raw("applicationId", "com.webtoapk.app")

val fExternal     = flag("enableExternal", true)
val fDownloads    = flag("enableDownloads", true)
val fFileChooser  = flag("enableFileChooser", true)
val fShare        = flag("enableShare", true)
val fBack         = flag("enableBack", true)

val configResDir = layout.buildDirectory.dir("generated/config-res").get().asFile
val configXml = File(configResDir, "values/config.xml")
configXml.parentFile.mkdirs()
configXml.writeText(
    """
    <?xml version="1.0" encoding="utf-8"?>
    <resources>
        <string name="app_name">${str(appName)}</string>
        <string name="config_start_url">${str(startUrl)}</string>
        <string name="config_internal_hosts">${str(internalHosts)}</string>
        <color name="app_theme">$themeColor</color>
        <color name="app_splash">$splashColor</color>
        <color name="app_splash_text">$splashText</color>
        <bool name="config_enable_external">$fExternal</bool>
        <bool name="config_enable_downloads">$fDownloads</bool>
        <bool name="config_enable_file_chooser">$fFileChooser</bool>
        <bool name="config_enable_share">$fShare</bool>
        <bool name="config_enable_back">$fBack</bool>
    </resources>
    """.trimIndent(),
    Charsets.UTF_8
)

android {
    namespace = "com.webtoapk.app"
    compileSdk = 34

    defaultConfig {
        applicationId = appId
        minSdk = 21
        targetSdk = 34
        versionCode = verCode
        versionName = verName
        resourceConfigurations += listOf("ar", "en")
    }

    sourceSets.getByName("main") {
        res.srcDir(configResDir)
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module")
    }
}
