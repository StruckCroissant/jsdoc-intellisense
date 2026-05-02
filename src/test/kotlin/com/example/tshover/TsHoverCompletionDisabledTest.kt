package com.example.tshover

import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.lsp4j.CompletionItem
import org.eclipse.lsp4j.CompletionItemTag

/**
 * Tests that LSP completions filter out internal TypeScript/Vue properties
 * while keeping legitimate completions.
 */
class TsHoverCompletionDisabledTest : BasePlatformTestCase() {

    fun testLspCompletionSupportIsOverridden() {
        val descriptor = TsHoverLspServerDescriptor(project)
        val support = descriptor.lspCompletionSupport

        assertNotNull("lspCompletionSupport should not be null", support)
        assertTrue(
            "lspCompletionSupport should be a custom override",
            support.javaClass != com.intellij.platform.lsp.api.customization.LspCompletionSupport::class.java
        )
    }

    fun testInternalPropertiesAreFiltered() {
        val internalNames = listOf(
            "__proto__", "__esModule", "__defineGetter__",
            "__defineSetter__", "__lookupGetter__", "__lookupSetter__",
            "__vue__componentAutoImport"
        )
        for (name in internalNames) {
            assertTrue(
                "'$name' should be filtered as internal",
                TsHoverLspServerDescriptor.isInternalCompletionItem(name, CompletionItem(name))
            )
        }
    }

    fun testAllDunderPropertiesAreFiltered() {
        val dunderNames = listOf(
            "__someInternal", "__vue__anything", "__brand",
            "__internal", "__type", "__computed"
        )
        for (name in dunderNames) {
            assertTrue(
                "'$name' should be filtered (starts with __)",
                TsHoverLspServerDescriptor.isInternalCompletionItem(name, CompletionItem(name))
            )
        }
    }

    fun testLegitimatePropertiesAreNotFiltered() {
        val legitimateNames = listOf(
            "toString", "valueOf", "constructor", "hasOwnProperty",
            "length", "map", "filter", "reduce", "title", "author",
            "result", "data", "value", "name", "type"
        )
        for (name in legitimateNames) {
            assertFalse(
                "'$name' should NOT be filtered",
                TsHoverLspServerDescriptor.isInternalCompletionItem(name, CompletionItem(name))
            )
        }
    }

    fun testSingleUnderscorePropertiesAreNotFiltered() {
        val singleUnderscoreNames = listOf("_id", "_private", "_value")
        for (name in singleUnderscoreNames) {
            assertFalse(
                "'$name' should NOT be filtered (single underscore is ok)",
                TsHoverLspServerDescriptor.isInternalCompletionItem(name, CompletionItem(name))
            )
        }
    }

    fun testDeprecatedUnderscorePropertiesAreFiltered() {
        val item = CompletionItem("_internalHelper")
        item.tags = listOf(CompletionItemTag.Deprecated)
        assertTrue(
            "Deprecated underscore property should be filtered",
            TsHoverLspServerDescriptor.isInternalCompletionItem("_internalHelper", item)
        )
    }

    fun testDeprecatedPublicPropertiesAreNotFiltered() {
        val item = CompletionItem("oldMethod")
        item.tags = listOf(CompletionItemTag.Deprecated)
        assertFalse(
            "Deprecated public property should NOT be filtered",
            TsHoverLspServerDescriptor.isInternalCompletionItem("oldMethod", item)
        )
    }
}
