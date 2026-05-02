package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests for [TsHoverSettings] state persistence and defaults.
 */
class TsHoverSettingsTest : BasePlatformTestCase() {

    override fun setUp() {
        super.setUp()
        // Reset to defaults before each test
        TsHoverSettings.getInstance(project).loadState(TsHoverSettings.State())
    }

    fun testDefaultStateHasEmptyPaths() {
        val settings = TsHoverSettings.getInstance(project)
        assertEquals("", settings.state.languageServerPath)
        assertEquals("", settings.state.nodeExecutablePath)
    }

    fun testLoadStatePersists() {
        val settings = TsHoverSettings.getInstance(project)
        val newState = TsHoverSettings.State(
            languageServerPath = "/custom/path/cli.mjs",
            nodeExecutablePath = "/usr/local/bin/node"
        )
        settings.loadState(newState)

        assertEquals("/custom/path/cli.mjs", settings.state.languageServerPath)
        assertEquals("/usr/local/bin/node", settings.state.nodeExecutablePath)
    }

    fun testGetStateReturnsSameInstance() {
        val settings = TsHoverSettings.getInstance(project)
        val state1 = settings.state
        val state2 = settings.state
        assertSame("getState should return same instance", state1, state2)
    }

    fun testLoadStateReplacesExistingState() {
        val settings = TsHoverSettings.getInstance(project)
        settings.loadState(TsHoverSettings.State(languageServerPath = "/first"))
        assertEquals("/first", settings.state.languageServerPath)

        settings.loadState(TsHoverSettings.State(languageServerPath = "/second"))
        assertEquals("/second", settings.state.languageServerPath)
    }

    fun testStateMutationIsPersisted() {
        val settings = TsHoverSettings.getInstance(project)
        settings.state.languageServerPath = "/mutated/path"
        assertEquals("/mutated/path", settings.state.languageServerPath)
    }
}


