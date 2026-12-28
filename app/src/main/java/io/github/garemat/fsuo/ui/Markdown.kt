package io.github.garemat.fsuo.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

/** The small part of Markdown that rules pages use. See AGENTS.md in FSUO-backend. */
sealed interface Block {
    data class Heading(val text: String) : Block
    data class Paragraph(val text: String) : Block
    data class Item(val marker: String, val text: String) : Block
    data class Note(val text: String) : Block
    data class Table(val header: List<String>, val rows: List<List<String>>) : Block
}

private val numbered = Regex("""(\d+)\.\s+(.*)""")
private val tableRule = Regex("""\|[\s:|-]+\|""")

fun parseMarkdown(source: String): List<Block> {
    val blocks = mutableListOf<Block>()
    val table = mutableListOf<List<String>>()
    var previousBlank = true

    fun endTable() {
        if (table.isNotEmpty()) blocks += Block.Table(table.first(), table.drop(1))
        table.clear()
    }

    for (raw in source.lines()) {
        val line = raw.trim()
        if (line.startsWith("|")) {
            if (!tableRule.matches(line) || line.none { it == '-' }) table += line.trim('|').split("|").map { it.trim() }
            previousBlank = false
            continue
        }
        endTable()
        val number = numbered.matchEntire(line)
        val last = blocks.lastOrNull()
        when {
            line.isEmpty() -> Unit
            line.startsWith("#") -> blocks += Block.Heading(line.trimStart('#').trim())
            line.startsWith("- ") -> blocks += Block.Item("•", line.drop(2))
            number != null -> blocks += Block.Item("${number.groupValues[1]}.", number.groupValues[2])
            line.startsWith(">") -> blocks += Block.Note(line.drop(1).trim())
            !previousBlank && last is Block.Paragraph -> blocks[blocks.lastIndex] = Block.Paragraph("${last.text} $line")
            else -> blocks += Block.Paragraph(line)
        }
        previousBlank = line.isEmpty()
    }
    endTable()
    return blocks
}

private val emphasis = Regex("""\*\*(.+?)\*\*|\*(.+?)\*""")

fun inlineStyles(text: String): AnnotatedString = buildAnnotatedString {
    var position = 0
    for (match in emphasis.findAll(text)) {
        append(text.substring(position, match.range.first))
        val bold = match.groupValues[1]
        if (bold.isNotEmpty()) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(bold) }
        } else {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(match.groupValues[2]) }
        }
        position = match.range.last + 1
    }
    append(text.substring(position))
}

@Composable
fun Markdown(source: String, modifier: Modifier = Modifier) {
    val blocks = remember(source) { parseMarkdown(source) }
    val body = MaterialTheme.typography.bodyLarge
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (block in blocks) when (block) {
            is Block.Heading -> SectionTitle(block.text)
            is Block.Paragraph -> Text(inlineStyles(block.text), style = body)
            is Block.Item -> Row {
                Text(block.marker, Modifier.width(26.dp), style = body, color = Palette.Gold)
                Text(inlineStyles(block.text), style = body)
            }
            is Block.Note -> Text(
                inlineStyles(block.text),
                Modifier.fillMaxWidth().background(Palette.PanelRaised, MaterialTheme.shapes.small).padding(12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Muted,
            )
            is Block.Table -> MarkdownTable(block)
        }
    }
}

@Composable
private fun MarkdownTable(table: Block.Table) {
    val rows = if (table.header.all { it.isEmpty() }) table.rows else listOf(table.header) + table.rows
    val hasHeader = rows.size > table.rows.size
    Column(Modifier.fillMaxWidth().border(1.dp, Palette.Line, MaterialTheme.shapes.small)) {
        rows.forEachIndexed { index, row ->
            val isHeader = hasHeader && index == 0
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min)
                    .background(if (isHeader) Palette.PanelRaised else if (index % 2 == 0) Palette.Panel else Palette.Background),
            ) {
                row.forEachIndexed { column, cell ->
                    if (column > 0) VerticalDivider(Modifier.fillMaxHeight(), color = Palette.Line)
                    Text(
                        inlineStyles(cell),
                        Modifier.weight(1f).padding(8.dp).semantics { if (isHeader) heading() },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isHeader || column == 0) FontWeight.Bold else null,
                    )
                }
            }
        }
    }
}
