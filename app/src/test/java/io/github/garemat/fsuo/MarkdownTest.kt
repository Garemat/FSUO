package io.github.garemat.fsuo

import io.github.garemat.fsuo.ui.Block
import io.github.garemat.fsuo.ui.inlineStyles
import io.github.garemat.fsuo.ui.parseMarkdown
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownTest {
    @Test fun `understands everything rules pages use`() {
        val blocks = parseMarkdown("One\ntwo\n\n## Head\n- item\n2. second\n> note\n\n| A | B |\n|---|---|\n| 1 | 2 |\n\nEnd")
        assertEquals(
            listOf(
                Block.Paragraph("One two"),
                Block.Heading("Head"),
                Block.Item("•", "item"),
                Block.Item("2.", "second"),
                Block.Note("note"),
                Block.Table(listOf("A", "B"), listOf(listOf("1", "2"))),
                Block.Paragraph("End"),
            ),
            blocks,
        )
    }

    @Test fun `bold and italic markers are removed from the text`() {
        assertEquals("a bold and italic", inlineStyles("a **bold** and *italic*").text)
    }
}
