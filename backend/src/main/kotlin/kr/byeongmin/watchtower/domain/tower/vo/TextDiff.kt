package kr.byeongmin.watchtower.domain.tower.vo

import kr.byeongmin.watchtower.global.utils.isNotNull
import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.diff.HistogramDiff
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.diff.RawTextComparator
import java.io.ByteArrayOutputStream

class TextDiff private constructor(
    val gitStyleDiff: String,
    val towerKeywords: List<String> = emptyList()
) {
    fun findChangesContaining(keywords: List<String>): TextDiff? {
        val hunksWithKeyword = gitStyleDiff.split(HUNK_HEADER)
            .filter { hunk -> hasKeywordInChangedLines(hunk, keywords) }
        if (hunksWithKeyword.isEmpty()) {
            return null
        }
        return TextDiff(gitStyleDiff = hunksWithKeyword.joinToString(separator = ""), towerKeywords = keywords)
    }

    private fun hasKeywordInChangedLines(hunk: String, keywords: List<String>): Boolean {
        val changedLines = hunk.lines().filter { it.startsWith("-") || it.startsWith("+") }
        val changedRawLines = changedLines.map { it.drop(1) }

        return changedRawLines.any { it.findAnyOf(keywords).isNotNull() }
    }

    companion object {
        private val HUNK_HEADER = Regex("(?<=\n)(?=@@ )")

        fun of(previousText: String, currentText: String): TextDiff {
            val previous = RawText(previousText.toByteArray(Charsets.UTF_8))
            val current = RawText(currentText.toByteArray(Charsets.UTF_8))
            val edits = HistogramDiff().diff(RawTextComparator.DEFAULT, previous, current)

            val diffOutput = ByteArrayOutputStream()
            DiffFormatter(diffOutput).use { it.format(edits, previous, current) }
            return TextDiff(diffOutput.toString(Charsets.UTF_8))
        }
    }
}
