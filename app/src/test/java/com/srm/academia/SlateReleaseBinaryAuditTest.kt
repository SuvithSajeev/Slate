package com.srm.academia

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

class SlateReleaseBinaryAuditTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        if (dir.name == "app") dir = dir.parentFile ?: dir
        return dir
    }

    @Test
    fun gradleVersionLockAndR8SigningConfigurationVerified() {
        val root = projectRoot()
        val gradleKts = File(root, "app/build.gradle.kts").readText()
        assertTrue(gradleKts.contains("""applicationId = "com.suvith.slate""""))
        assertTrue(gradleKts.contains("""namespace = "com.srm.academia""""))
        assertTrue(gradleKts.contains("versionCode = 1"))
        assertTrue(gradleKts.contains("""versionName = "1.0""""))
        assertTrue(gradleKts.contains("""archivesName.set("Slate-v${'$'}{android.defaultConfig.versionName}")"""))
        assertTrue(gradleKts.contains("isMinifyEnabled = true"))
        assertTrue(gradleKts.contains("isShrinkResources = true"))
        assertTrue(gradleKts.contains("isDebuggable = false"))
        assertTrue(gradleKts.contains("""signingConfig = signingConfigs.getByName("release")"""))

        val proguard = File(root, "app/proguard-rules.pro").readText()
        assertTrue(proguard.contains("-keepattributes JavascriptInterface"))
        assertTrue(proguard.contains("assumenosideeffects class android.util.Log"))
        assertTrue(proguard.contains("PortalSyncWorker"))
        assertTrue(proguard.contains("SlateFullBackupBundle"))

        val gitignore = File(root, ".gitignore").readText()
        assertTrue(gitignore.contains("*.jks"))
        assertTrue(gitignore.contains("keystore.properties"))
        assertTrue(gitignore.contains("app/build/"))
    }

    @Test
    fun builtReleaseApkAndMappingAuditWhenPresent() {
        val root = projectRoot()
        val releaseApk = File(root, "app/build/outputs/apk/release/Slate-v1.0-release.apk")
        val mappingFile = File(root, "app/build/outputs/mapping/release/mapping.txt")
        if (!releaseApk.exists()) {
            // Release artifact is built right after debug unit tests & lintRelease pass in Block 11
            return
        }
        assertTrue("Release APK must be non-empty", releaseApk.length() > 100_000L)
        assertTrue("R8 mapping.txt must be emitted when minifyEnabled = true", mappingFile.exists())

        ZipFile(releaseApk).use { zip ->
            val entries = zip.entries().asSequence().map { it.name }.toList()
            assertTrue("Release APK must contain classes.dex", entries.any { it.startsWith("classes") && it.endsWith(".dex") })
            assertTrue("Release APK must contain AndroidManifest.xml", entries.contains("AndroidManifest.xml"))
            assertTrue("Release APK must contain resources.arsc", entries.contains("resources.arsc"))
            assertFalse("Release APK must NEVER package keystore.properties or .jks", entries.any {
                it.endsWith(".jks") || it.contains("keystore.properties")
            })
        }
    }
}
