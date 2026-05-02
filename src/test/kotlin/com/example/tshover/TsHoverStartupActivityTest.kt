package com.example.tshover

import com.intellij.codeInsight.hints.declarative.DeclarativeInlayHintsSettings
import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests that the startup activity correctly disables built-in JS/TS
 * type hints so our LSP-powered hints don't appear as duplicates.
 */
class TsHoverStartupActivityTest : BasePlatformTestCase() {

    fun testBuiltinJsTypeHintsDisabledAfterStartup() {
        val settings = DeclarativeInlayHintsSettings.getInstance()

        // Simulate what the startup activity does
        val activity = TsHoverStartupActivity()
        kotlinx.coroutines.runBlocking {
            activity.execute(project)
        }

        // Built-in JS provider should now be disabled
        assertFalse(
            "js.type.hints should be disabled after startup",
            settings.isProviderEnabled("js.type.hints") ?: true
        )
    }

    fun testCustomProviderRemainsEnabled() {
        val settings = DeclarativeInlayHintsSettings.getInstance()

        // Run startup
        kotlinx.coroutines.runBlocking {
            TsHoverStartupActivity().execute(project)
        }

        // Our custom providers should remain enabled (not touched)
        val jsEnabled = settings.isProviderEnabled("ts.hover.type.hints.js")
        assertTrue(
            "ts.hover.type.hints.js should remain enabled (null=default=enabled or true)",
            jsEnabled == null || jsEnabled
        )
    }

    fun testIdempotent() {
        val settings = DeclarativeInlayHintsSettings.getInstance()

        // Run twice — should not error
        kotlinx.coroutines.runBlocking {
            TsHoverStartupActivity().execute(project)
            TsHoverStartupActivity().execute(project)
        }

        assertFalse(
            "js.type.hints should still be disabled after second run",
            settings.isProviderEnabled("js.type.hints") ?: true
        )
    }
}


