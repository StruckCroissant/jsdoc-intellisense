package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests for [TsHoverSettingsConfigurable] UI logic.
 */
class TsHoverSettingsConfigurableTest : BasePlatformTestCase() {

    fun testDisplayName() {
        val configurable = TsHoverSettingsConfigurable(project)
        assertEquals("TS Hover", configurable.displayName)
    }

    fun testCreateComponentReturnsNonNull() {
        val configurable = TsHoverSettingsConfigurable(project)
        val component = configurable.createComponent()
        assertNotNull("createComponent should return a JComponent", component)
        configurable.disposeUIResources()
    }

    fun testIsModifiedReturnsFalseInitially() {
        val configurable = TsHoverSettingsConfigurable(project)
        configurable.createComponent()
        assertFalse("Should not be modified initially", configurable.isModified)
        configurable.disposeUIResources()
    }

    fun testApplyPersistsSettings() {
        val settings = TsHoverSettings.getInstance(project)
        settings.loadState(TsHoverSettings.State())

        val configurable = TsHoverSettingsConfigurable(project)
        configurable.createComponent()
        configurable.apply()

        // After apply with defaults, settings should still be empty
        assertEquals("", settings.state.languageServerPath)
        assertEquals("", settings.state.nodeExecutablePath)
        configurable.disposeUIResources()
    }

    fun testResetRestoresSettings() {
        val settings = TsHoverSettings.getInstance(project)
        settings.loadState(TsHoverSettings.State(languageServerPath = "/some/path"))

        val configurable = TsHoverSettingsConfigurable(project)
        configurable.createComponent()
        configurable.reset()

        // After reset, isModified should be false
        assertFalse("Should not be modified after reset", configurable.isModified)
        configurable.disposeUIResources()
    }

    fun testDisposeUIResourcesCleansUp() {
        val configurable = TsHoverSettingsConfigurable(project)
        configurable.createComponent()
        configurable.disposeUIResources()

        // Should not throw — fields are nulled out
        // Calling disposeUIResources again should also be safe
        configurable.disposeUIResources()
    }
}

