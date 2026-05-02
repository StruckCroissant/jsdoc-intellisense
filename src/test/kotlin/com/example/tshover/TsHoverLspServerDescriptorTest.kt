package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import java.io.File

/**
 * Tests for [TsHoverLspServerDescriptor] initialization logic.
 * Uses the IntelliJ test framework with a light project fixture.
 */
class TsHoverLspServerDescriptorTest : BasePlatformTestCase() {

    override fun getTestDataPath(): String =
        "src/test/resources/testFixtures"

    fun testInitializationOptionsContainTsserver() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val options = descriptor.createInitializationOptions()
        assertTrue("Options should be a Map", options is Map<*, *>)

        val map = options as Map<*, *>
        val tsserver = map["tsserver"] as? Map<*, *>
        assertNotNull("Should have tsserver key", tsserver)
        assertNotNull("Should have path", tsserver!!["path"])
        assertTrue("tsserver path should end with tsserver.js",
            (tsserver["path"] as String).endsWith("tsserver.js"))
    }

    fun testInitializationOptionsContainPreferences() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val options = descriptor.createInitializationOptions() as Map<*, *>

        val preferences = options["preferences"] as? Map<*, *>
        assertNotNull("Should have preferences key", preferences)
    }

    fun testFindTsdkPathReturnsAbsolutePath() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val tsdk = descriptor.findTsdkPath()
        // Should always be absolute, never a bare relative path
        assertTrue(
            "tsdk should be absolute, got: $tsdk",
            tsdk.startsWith("/") || tsdk.matches(Regex("^[A-Z]:.*"))
        )
    }

    fun testSupportedFileExtensions() {
        val supported = listOf("js", "mjs", "cjs", "vue")
        val unsupported = listOf("ts", "tsx", "json", "css", "html", "md", "xml")

        for (ext in supported) {
            val file = myFixture.configureByText("test.$ext", "")
            assertTrue("$ext should be supported", isTsHoverSupportedFile(file.virtualFile))
        }

        for (ext in unsupported) {
            val file = myFixture.configureByText("test.$ext", "")
            assertFalse("$ext should not be supported", isTsHoverSupportedFile(file.virtualFile))
        }
    }
}
