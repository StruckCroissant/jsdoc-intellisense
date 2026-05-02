package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase

/**
 * Tests that [isTsHoverSupportedFile] correctly identifies supported file types.
 */
class SupportedFileTest : BasePlatformTestCase() {

    fun testJsFilesAreSupported() {
        assertSupported("test.js", true)
    }

    fun testMjsFilesAreSupported() {
        assertSupported("test.mjs", true)
    }

    fun testCjsFilesAreSupported() {
        assertSupported("test.cjs", true)
    }

    fun testTsFilesAreNotSupported() {
        assertSupported("test.ts", false)
    }

    fun testTsxFilesAreNotSupported() {
        assertSupported("test.tsx", false)
    }

    fun testVueFilesAreSupported() {
        assertSupported("test.vue", true)
    }

    fun testJsonFilesAreNotSupported() {
        assertSupported("package.json", false)
    }

    fun testCssFilesAreNotSupported() {
        assertSupported("style.css", false)
    }

    fun testHtmlFilesAreNotSupported() {
        assertSupported("index.html", false)
    }

    fun testUppercaseExtensionsAreSupported() {
        assertSupported("test.JS", true)
        assertSupported("test.Vue", true)
    }

    private fun assertSupported(filename: String, expected: Boolean) {
        val psiFile = myFixture.configureByText(filename, "// test")
        assertEquals(
            "Expected $filename to be ${if (expected) "" else "not "}supported",
            expected,
            isTsHoverSupportedFile(psiFile.virtualFile)
        )
    }
}


