package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests for [TsHoverInlayHintsProvider] collector creation logic.
 */
class TsHoverInlayHintsProviderTest : BasePlatformTestCase() {

    fun testCreateCollectorReturnsNullForUnsupportedFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.json", "{}")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNull("Should return null for unsupported file type", collector)
    }

    fun testCreateCollectorReturnsNonNullForJsFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.js", "const x = 1;")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNotNull("Should return collector for JS file", collector)
    }

    fun testCreateCollectorReturnsNonNullForMjsFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.mjs", "export const x = 1;")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNotNull("Should return collector for MJS file", collector)
    }

    fun testCreateCollectorReturnsNonNullForCjsFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.cjs", "const x = 1;")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNotNull("Should return collector for CJS file", collector)
    }

    fun testCreateCollectorReturnsNonNullForVueFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.vue", "<script>const x = 1;</script>")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNotNull("Should return collector for Vue file", collector)
    }

    fun testCreateCollectorReturnsNullForTsFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.ts", "const x: number = 1;")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNull("Should return null for TS file", collector)
    }

    fun testCreateCollectorReturnsNullForCssFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.css", "body {}")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNull("Should return null for CSS file", collector)
    }

    fun testCreateCollectorReturnsNullForHtmlFile() {
        val provider = TsHoverInlayHintsProvider()
        val psiFile = myFixture.configureByText("test.html", "<html></html>")
        val collector = provider.createCollector(psiFile, myFixture.editor)
        assertNull("Should return null for HTML file", collector)
    }
}

