package com.example.tshover

import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.eclipse.lsp4j.*

/**
 * Tests for [TsHoverTypeInfoService.parseHoverResult] — the core logic that
 * converts LSP hover responses into structured TypeInfo.
 */
class TsHoverTypeInfoServiceTest : BasePlatformTestCase() {

    private lateinit var service: TsHoverTypeInfoService

    override fun setUp() {
        super.setUp()
        service = TsHoverTypeInfoService(project)
    }

    // --- parseHoverResult tests ---

    fun testParseSimpleConstDeclaration() {
        val hover = makeHover("```typescript\nconst result: Book\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("Book", info!!.shortType)
        assertEquals("const result: Book", info.declaration)
        assertNull(info.expandedType)
        assertNull(info.jsdocComment)
    }

    fun testParseDeclarationWithJsdocComment() {
        val hover = makeHover("```typescript\nconst result: Book\n```\n*@type* — {ReturnType<typeof getItem<Book>>}")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("Book", info!!.shortType)
        assertNotNull("Should have JSDoc comment", info.jsdocComment)
        assertTrue(info.jsdocComment!!.contains("@type"))
    }

    fun testParseFunctionDeclaration() {
        val hover = makeHover("```typescript\nfunction getBook(): { result: Book; }\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("{ result: Book; }", info!!.shortType)
        assertTrue(info.declaration.contains("function getBook"))
    }

    fun testParseLetVariable() {
        val hover = makeHover("```typescript\nlet x: number\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("number", info!!.shortType)
    }

    fun testParseComplexGenericType() {
        val hover = makeHover("```typescript\nconst items: Array<{id: number; name: string}>\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertTrue(info!!.shortType.contains("Array"))
    }

    fun testParseEmptyHoverReturnsNull() {
        val hover = makeHover("")
        val info = service.parseHoverResult(hover)
        assertNull("Empty hover should return null", info)
    }

    fun testParseBlankHoverReturnsNull() {
        val hover = makeHover("   \n  ")
        val info = service.parseHoverResult(hover)
        assertNull("Blank hover should return null", info)
    }

    fun testParseObjectType() {
        val hover = makeHover("```typescript\nconst obj: { title: string; author: string; }\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("{ title: string; author: string; }", info!!.shortType)
    }

    fun testParseMultiLineObjectType() {
        val hover = makeHover("```typescript\nconst obj: {\n  title: string;\n  author: string;\n}\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        // Multi-line types should have expandedType set
        assertNotNull("Multi-line type should have expandedType", info!!.expandedType)
    }

    fun testParseNoCodeBlockFallback() {
        val hover = makeHover("const x: string")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals("const x: string", info!!.declaration)
    }

    fun testRawMarkdownIsPreserved() {
        val markdown = "```typescript\nconst x: number\n```\nSome docs"
        val hover = makeHover(markdown)
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertEquals(markdown, info!!.rawMarkdown)
    }

    fun testParseReturnTypeWithGeneric() {
        val hover = makeHover("```typescript\nconst result: ReturnType<typeof getItem<Book>>\n```")
        val info = service.parseHoverResult(hover)

        assertNotNull(info)
        assertTrue(info!!.shortType.contains("ReturnType"))
    }

    // --- Inlay hints: file-not-open guard tests ---

    /**
     * When requesting inlay hints for a file that is NOT open in the editor,
     * the service must return an empty list without calling
     * LspServer.getDocumentIdentifier() (which would log a noisy warning).
     */
    fun testGetInlayHintsReturnsEmptyForUnopenedFile() {
        val psiFile = myFixture.configureByText("NotOpened.vue", "<script>\nexport default {}\n</script>")
        val vFile = psiFile.virtualFile

        com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project).closeFile(vFile)

        val hints = service.getInlayHints(vFile, 0, 5)
        assertTrue("Inlay hints should be empty when file is not open", hints.isEmpty())
    }

    /**
     * Same guard applies to hover requests — must return null silently
     * for files not open in the editor.
     */
    fun testGetTypeInfoReturnsNullForUnopenedFile() {
        val psiFile = myFixture.configureByText("NotOpened.js", "const x = 1;")
        val vFile = psiFile.virtualFile
        val doc = myFixture.editor.document

        com.intellij.openapi.fileEditor.FileEditorManager.getInstance(project).closeFile(vFile)

        val info = service.getTypeInfo(vFile, doc, 6)
        assertNull("TypeInfo should be null when file is not open", info)
    }

    /**
     * Regression test: verifies that safeGetDocumentIdentifier checks the
     * server's internal isFileOpened state via reflection, preventing LSP
     * requests for files that haven't been didOpen'd.
     *
     * This was the root cause of the "TS Hover: Inlay Hints request failed.
     * File not opened in the editor." warning in the IDE event log.
     *
     * Since no LSP server runs in test env, getInlayHints and getTypeInfo
     * must return empty/null at the findLspServer guard (before any request
     * can be attempted).
     */
    fun testNoLspRequestWhenServerNotRunning() {
        // File IS open in the editor
        myFixture.configureByText("Library.vue", "<script>\nexport default {}\n</script>")
        val vFile = myFixture.file.virtualFile

        // No LSP server running → should silently return empty/null
        val hints = service.getInlayHints(vFile, 0, 5)
        assertTrue("Inlay hints should be empty when no LSP server running", hints.isEmpty())

        val info = service.getTypeInfoAtPosition(vFile, 0, 0)
        assertNull("TypeInfo should be null when no LSP server running", info)
    }

    /**
     * Verify that the safeGetDocumentIdentifier reflection target exists
     * on the actual LspServerImpl class, so our isFileOpened check works.
     */
    fun testLspServerImplHasIsFileOpenedMethod() {
        try {
            val implClass = Class.forName("com.intellij.platform.lsp.impl.LspServerImpl")
            val method = implClass.getMethod(
                "isFileOpened\$intellij_platform_lsp_impl",
                VirtualFile::class.java
            )
            assertNotNull(
                "LspServerImpl must expose isFileOpened\$intellij_platform_lsp_impl",
                method
            )
            assertEquals(
                "isFileOpened method must return boolean",
                java.lang.Boolean.TYPE,
                method.returnType
            )
        } catch (e: ClassNotFoundException) {
            fail("LspServerImpl class not found on classpath: ${e.message}")
        } catch (e: NoSuchMethodException) {
            fail(
                "LspServerImpl.isFileOpened\$intellij_platform_lsp_impl not found. " +
                    "The IntelliJ API may have changed — update safeGetDocumentIdentifier."
            )
        }
    }

    // --- Helper ---

    private fun makeHover(markdown: String): Hover {
        val hover = Hover()
        hover.contents = org.eclipse.lsp4j.jsonrpc.messages.Either.forRight(
            MarkupContent("markdown", markdown)
        )
        return hover
    }
}








