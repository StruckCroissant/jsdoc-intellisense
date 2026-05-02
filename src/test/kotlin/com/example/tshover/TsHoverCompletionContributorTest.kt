package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests that [TsHoverCompletionContributor] is properly configured
 * to suppress non-LSP completions for supported files.
 */
class TsHoverCompletionContributorTest : BasePlatformTestCase() {

    fun testContributorOnlyActivatesForSupportedFiles() {
        val contributor = TsHoverCompletionContributor()

        // JS file should be supported
        val jsFile = myFixture.configureByText("test.js", "const x = {};x.<caret>")
        assertTrue(
            "JS files should be supported",
            isTsHoverSupportedFile(jsFile.virtualFile)
        )

        // Vue file should be supported
        val vueFile = myFixture.configureByText("test.vue", "<script>const x = {};x.<caret></script>")
        assertTrue(
            "Vue files should be supported",
            isTsHoverSupportedFile(vueFile.virtualFile)
        )

        // JSON file should NOT be supported
        val jsonFile = myFixture.configureByText("test.json", "{}")
        assertFalse(
            "JSON files should not be supported",
            isTsHoverSupportedFile(jsonFile.virtualFile)
        )
    }

    fun testContributorDoesNotActivateForUnsupportedFiles() {
        val contributor = TsHoverCompletionContributor()

        // TS files are not in our supported set
        val tsFile = myFixture.configureByText("test.ts", "const x = {};x.")
        assertFalse(
            "TS files should not be supported by our contributor",
            isTsHoverSupportedFile(tsFile.virtualFile)
        )

        // CSS files should not be supported
        val cssFile = myFixture.configureByText("test.css", "body {}")
        assertFalse(
            "CSS files should not be supported by our contributor",
            isTsHoverSupportedFile(cssFile.virtualFile)
        )
    }
}

