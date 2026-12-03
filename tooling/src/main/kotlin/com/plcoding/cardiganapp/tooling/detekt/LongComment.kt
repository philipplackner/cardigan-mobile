package com.plcoding.cardiganapp.tooling.detekt

import com.intellij.psi.PsiComment
import dev.detekt.api.Config
import dev.detekt.api.Configuration
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.Rule
import dev.detekt.api.config
import org.jetbrains.kotlin.kdoc.psi.api.KDoc
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.psiUtil.collectDescendantsOfType

/**
 * Reports a long line or block comment, which usually says what the code does. KDoc is never reported.
 *
 * Line comments on consecutive lines form one comment; a comment after code on the same line stands alone.
 * A comment is long when it has more than [maxLines] lines of text or more than [maxLength] characters of
 * text, without the comment markers and indentation. A long comment that explains why starts with `why:`
 * and is kept. Comments starting with `Break vectors:` are test plans and are kept too.
 */
class LongComment(
    config: Config,
) : Rule(
        config,
        "Comments should explain why in one short line. Long comments usually describe what the code does.",
    ) {
    @Configuration("the most lines of text a comment may have")
    private val maxLines: Int by config(DEFAULT_MAX_LINES)

    @Configuration("the most characters of text a comment may have")
    private val maxLength: Int by config(DEFAULT_MAX_LENGTH)

    override fun visitKtFile(file: KtFile) {
        super.visitKtFile(file)
        commentBlocks(file)
            .filterNot { block -> EXEMPT_PREFIXES.any { block.text.startsWith(it) } }
            .filter { it.lines.size > maxLines || it.text.length > maxLength }
            .forEach { block ->
                report(
                    Finding(
                        Entity.from(block.first),
                        "Long comment (${block.lines.size} lines, ${block.text.length} characters). " +
                            "If it explains why, start it with `why:`. Otherwise remove it or shorten it to one line.",
                    ),
                )
            }
    }

    private fun commentBlocks(file: KtFile): List<CommentBlock> {
        val collector = CommentBlockCollector(file.text)
        file
            .collectDescendantsOfType<PsiComment> { it !is KDoc }
            .sortedBy { it.textRange.startOffset }
            .forEach(collector::add)
        return collector.finish()
    }

    private class CommentBlockCollector(
        private val source: String,
    ) {
        private val blocks = mutableListOf<CommentBlock>()
        private var lineRun = mutableListOf<PsiComment>()
        private var lastLine = -1

        fun add(comment: PsiComment) {
            val line = source.lineAt(comment.textRange.startOffset)
            val ownLine = source.startsOwnLine(comment.textRange.startOffset)
            val isLineComment = comment.tokenType == KtTokens.EOL_COMMENT
            when {
                isLineComment && ownLine && line == lastLine + 1 && lineRun.isNotEmpty() -> {
                    lineRun += comment
                }

                isLineComment && ownLine -> {
                    closeRun()
                    lineRun += comment
                }

                else -> {
                    closeRun()
                    blocks += CommentBlock(comment, comment.textLines())
                }
            }
            lastLine = if (ownLine && isLineComment) line else -1
        }

        fun finish(): List<CommentBlock> {
            closeRun()
            return blocks
        }

        private fun closeRun() {
            if (lineRun.isNotEmpty()) blocks += CommentBlock(lineRun.first(), lineRun.flatMap { it.textLines() })
            lineRun = mutableListOf()
        }
    }

    private class CommentBlock(
        val first: PsiComment,
        val lines: List<String>,
    ) {
        val text: String = lines.joinToString(" ")
    }

    private companion object {
        const val DEFAULT_MAX_LINES = 2
        const val DEFAULT_MAX_LENGTH = 149
        val EXEMPT_PREFIXES = listOf("why:", "Break vectors:")
    }
}

private fun PsiComment.textLines(): List<String> =
    if (tokenType == KtTokens.EOL_COMMENT) {
        listOf(text.removePrefix("//").trim()).filter { it.isNotEmpty() }
    } else {
        text
            .removePrefix("/*")
            .removeSuffix("*/")
            .lines()
            .map {
                it
                    .trim()
                    .removePrefix("*")
                    .trim()
            }.filter { it.isNotEmpty() }
    }

private fun String.lineAt(offset: Int): Int = substring(0, offset).count { it == '\n' }

private fun String.startsOwnLine(offset: Int): Boolean = substring(0, offset).substringAfterLast('\n').isBlank()
