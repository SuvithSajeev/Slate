package com.srm.academia

import com.srm.academia.data.model.AppModule
import com.srm.academia.ui.components.DockLayoutPolicy
import com.srm.academia.ui.components.InAppLogoMode
import com.srm.academia.ui.components.SlateLogoResolver
import com.srm.academia.ui.components.SlateMorphShapeEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SlateVisualAndLayoutRegressionTest {

    private fun projectRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".")
        if (dir.name == "app") dir = dir.parentFile ?: dir
        return dir
    }

    @Test
    fun dualLogoResolverMatchesAppearanceAndManualOverrides() {
        assertEquals(R.drawable.ic_slate_logo_dark, SlateLogoResolver.resolveLogoDrawableRes(InAppLogoMode.AUTO, isDarkMode = true))
        assertEquals(R.drawable.ic_slate_logo_light, SlateLogoResolver.resolveLogoDrawableRes(InAppLogoMode.AUTO, isDarkMode = false))
        assertEquals(R.drawable.ic_slate_logo_light, SlateLogoResolver.resolveLogoDrawableRes(InAppLogoMode.LIGHT_BADGE, isDarkMode = true))
        assertEquals(R.drawable.ic_slate_logo_dark, SlateLogoResolver.resolveLogoDrawableRes(InAppLogoMode.DARK_BADGE, isDarkMode = false))
    }

    @Test
    fun launcherAliasesAndAdaptiveResourcesExistCorrectly() {
        val root = projectRoot()
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(manifest.contains("""android:name=".LauncherDarkAlias""""))
        assertTrue(manifest.contains("""android:name=".LauncherLightAlias""""))
        assertTrue(File(root, "app/src/main/res/drawable/ic_slate_logo_light.xml").exists())
        assertTrue(File(root, "app/src/main/res/drawable/ic_slate_logo_dark.xml").exists())
        assertTrue(File(root, "app/src/main/res/drawable/ic_launcher_monochrome.xml").exists())
        assertTrue(File(root, "app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml").exists())
        assertTrue(File(root, "app/src/main/res/mipmap-anydpi-v26/ic_launcher_light.xml").exists())
    }

    @Test
    fun morphLoaderShapeEngineHas8StagesAnd128FinitePointsAcrossLoop() {
        assertEquals(8, SlateMorphShapeEngine.STAGE_COUNT)
        assertEquals(128, SlateMorphShapeEngine.POINT_COUNT)
        val samples = 64
        for (i in 0..samples) {
            val t = i.toFloat() / samples
            val contour = SlateMorphShapeEngine.interpolateContour(t)
            assertEquals(128, contour.size)
            assertTrue(contour.all { it.x.isFinite() && it.y.isFinite() && it.x in -1.2f..1.2f && it.y in -1.2f..1.2f })
        }
        assertTrue(SlateMorphShapeEngine.isStarStage(6f / 8f + 0.01f))
        assertTrue(SlateMorphShapeEngine.isStarStage(7f / 8f + 0.01f))
        assertFalse(SlateMorphShapeEngine.isStarStage(0.1f))
    }

    @Test
    fun noCircularProgressIndicatorRemainsInProductionSources() {
        val root = projectRoot()
        val javaDir = File(root, "app/src/main/java")
        val offenders = javaDir.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { file ->
                val text = file.readText()
                text.contains("CircularProgressIndicator(") ||
                    text.contains("import androidx.compose.material3.CircularProgressIndicator")
            }
            .map { it.name }
            .toList()
        assertTrue("Zero CircularProgressIndicator allowed, found in: $offenders", offenders.isEmpty())
    }

    @Test
    fun compactDockPolicyAndOpaqueModalAntiWrapAudit() {
        assertFalse(DockLayoutPolicy.isCompactPillModule(AppModule.PORTAL))
        assertTrue(DockLayoutPolicy.isCompactPillModule(AppModule.TASKS))
        assertTrue(DockLayoutPolicy.isCompactPillModule(AppModule.MONEY))

        val root = projectRoot()
        val messScreen = File(root, "app/src/main/java/com/srm/academia/ui/screens/MessMenuScreen.kt").readText()
        assertTrue("EditMessMenuDialog must use OpaqueDialogContainer", messScreen.contains("OpaqueDialogContainer"))
        assertTrue("EditMessMenuDialog must force single-line buttons", messScreen.contains("softWrap = false"))

        val moneySheets = File(root, "app/src/main/java/com/srm/academia/ui/screens/MoneySheets.kt").readText()
        assertTrue("MoneySheets must use OpaqueDialogContainer", moneySheets.contains("OpaqueDialogContainer"))
        assertTrue("MoneySheets buttons must prevent single-letter wrapping", moneySheets.contains("softWrap = false"))

        val tasksSheets = File(root, "app/src/main/java/com/srm/academia/ui/screens/TasksSheets.kt").readText()
        assertTrue("TasksSheets must use OpaqueDialogContainer", tasksSheets.contains("OpaqueDialogContainer"))

        val loaderFile = File(root, "app/src/main/java/com/srm/academia/ui/components/SlateMorphLoader.kt").readText()
        assertTrue("Exact SRM non-affiliation disclaimer must exist",
            loaderFile.contains("is an independent student project and is not affiliated with, endorsed by, or connected to SRMIST."))
    }
}
