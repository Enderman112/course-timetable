package com.enderman112.course.core.imports

/**
 * The single path from a draft to Room. prepare/revise never call saveImported.
 */
class ImportCoordinator(private val store: ImportStore) {
    suspend fun prepare(draft: ImportDraft, periodCount: Int): ImportSession {
        val existing = store.allCourses()
        return ImportSession(
            draft = draft,
            review = ImportReviewer.review(draft, existing, periodCount),
            existing = existing,
            periodCount = periodCount,
        )
    }

    fun revise(session: ImportSession, draft: ImportDraft): ImportSession =
        session.copy(draft = draft, review = ImportReviewer.review(draft, session.existing, session.periodCount))

    suspend fun commit(
        session: ImportSession,
        selectedDraftIds: Set<String>? = null,
        replaceExisting: Boolean = false,
    ): ImportCommitResult {
        // Re-read and re-review at commit time so stale UI state cannot bypass conflicts or validation.
        val existing = store.allCourses()
        val review = ImportReviewer.review(session.draft, existing, session.periodCount)
        val selected = review.entries.filter { entry ->
            entry.valid && (selectedDraftIds == null || entry.draftId in selectedDraftIds)
        }
        val courses = selected.mapNotNull { it.normalized }.map { course ->
            // Imported rows are always new rows; replacing is expressed by replaceExisting.
            course.copy(id = 0L)
        }
        require(courses.isNotEmpty()) { "没有可导入的有效课程" }
        store.saveImported(courses, replaceExisting)
        return ImportCommitResult(
            savedCount = courses.size,
            skippedCount = session.draft.courses.size - courses.size,
            duplicateCount = review.duplicateCount,
            conflictCount = review.conflictCount,
        )
    }
}
