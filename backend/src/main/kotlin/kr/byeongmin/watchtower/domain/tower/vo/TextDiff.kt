package kr.byeongmin.watchtower.domain.tower.vo

import org.eclipse.jgit.diff.DiffFormatter
import org.eclipse.jgit.diff.HistogramDiff
import org.eclipse.jgit.diff.RawText
import org.eclipse.jgit.diff.RawTextComparator
import java.io.ByteArrayOutputStream

class TextDiff private constructor(
    val unifiedDiff: String
) {
    companion object {
        fun of(previousText: String, currentText: String): TextDiff {
            val previous = RawText(previousText.toByteArray(Charsets.UTF_8))
            val current = RawText(currentText.toByteArray(Charsets.UTF_8))
            val edits = HistogramDiff().diff(RawTextComparator.DEFAULT, previous, current)

            val unifiedDiff = ByteArrayOutputStream()
            DiffFormatter(unifiedDiff).use { it.format(edits, previous, current) }
            return TextDiff(unifiedDiff.toString(Charsets.UTF_8))
        }
    }
}
