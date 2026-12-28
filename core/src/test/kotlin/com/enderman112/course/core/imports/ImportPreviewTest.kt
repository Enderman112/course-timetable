package com.enderman112.course.core.imports

import com.enderman112.course.core.model.Course
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class FakeImportStore(initial: List<Course> = emptyList()) : ImportStore {
    val saved = initial.toMutableList()
    var saveCalls = 0
    var lastReplaceFlag: Boolean? = null

    override suspend fun allCourses(): List<Course> = saved.toList()
    override suspend fun saveImported(courses: List<Course>, replaceExisting: Boolean) {
        saveCalls++
        lastReplaceFlag = replaceExisting
        if (replaceExisting) saved.clear()
        courses.forEachIndexed { index, course ->
            saved += course.copy(id = if (course.id == 0L) (saved.maxOfOrNull { it.id } ?: 0L) + 1 + index else course.id)
        }
    }
}

class ImportPreviewTest {
    private fun draft(courses: List<DraftCourse>) = ImportDraft(
        source = ImportSource.PASTE_TEXT,
        sourceLabel = "测试",
        courses = courses,
    )

    private fun item(id: String, course: Course) = DraftCourse(id, course)

    private val validA = Course(name = " 高等数学 ", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, weeks = "1-16周", teacher = " 张老师 ")
    private val validB = Course(name = "大学英语", dayOfWeek = 2, startPeriod = 3, endPeriod = 4, weeks = "1-8,10-16双")
    private val invalidWeeks = Course(name = "坏周次", dayOfWeek = 3, startPeriod = 1, endPeriod = 2, weeks = "abc")

    @Test
    fun prepareAndReviseNeverWriteToStore() = runTest {
        val store = FakeImportStore()
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("a", validA), item("bad", invalidWeeks), item("b", validB))), 12)
        assertEquals(0, store.saveCalls)
        assertTrue(store.saved.isEmpty())
        assertEquals(3, session.review.entries.size)
        assertEquals(2, session.review.validEntries.size)
        assertEquals(1, session.review.errorCount)
        assertFalse(session.review.entries[1].valid)
        assertTrue(session.review.entries[1].errors.any { it.contains("周次") })

        val revised = coordinator.revise(session, draft(listOf(item("a", validA.copy(name = "线性代数")), item("b", validB))))
        assertEquals(0, store.saveCalls)
        assertTrue(store.saved.isEmpty())
        assertEquals("线性代数", revised.review.entries.first().normalized?.name)
        assertEquals("1-16", revised.review.entries.first().normalized?.weeks)
    }

    @Test
    fun commitIsTheOnlyWriteAndDropsInvalidItems() = runTest {
        val store = FakeImportStore()
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("a", validA), item("bad", invalidWeeks), item("b", validB))), 12)
        val result = coordinator.commit(session)
        assertEquals(1, store.saveCalls)
        assertEquals(2, result.savedCount)
        assertEquals(1, result.skippedCount)
        assertEquals(2, store.saved.size)
        assertEquals(false, store.lastReplaceFlag)
        assertTrue(store.saved.all { it.id > 0 })
        assertEquals("高等数学", store.saved[0].name)
        assertEquals("张老师", store.saved[0].teacher)
    }

    @Test
    fun commitRechecksStaleSessionAndHonorsSelection() = runTest {
        val existing = Course(id = 1, name = "已有课", dayOfWeek = 1, startPeriod = 1, endPeriod = 2, weeks = "1-16")
        val store = FakeImportStore(listOf(existing))
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("a", validA), item("b", validB))), 12)
        assertEquals(1, session.review.conflictCount)
        assertTrue(session.review.entries.first().conflicts.any { it.contains("已有课") })
        assertEquals(0, store.saveCalls)
        val result = coordinator.commit(session, selectedDraftIds = setOf("b"))
        assertEquals(1, result.savedCount)
        assertEquals(1, result.skippedCount)
        assertEquals(2, store.saved.size)
    }

    @Test
    fun commitRejectsEmptySelectionWithoutWriting() = runTest {
        val store = FakeImportStore()
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("bad", invalidWeeks))), 12)
        assertFailsWith<IllegalArgumentException> { coordinator.commit(session) }
        assertEquals(0, store.saveCalls)
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun replaceExistingClearsThenInserts() = runTest {
        val store = FakeImportStore(listOf(Course(id = 9, name = "旧课", weeks = "1-16")))
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("b", validB))), 12)
        val result = coordinator.commit(session, replaceExisting = true)
        assertEquals(true, store.lastReplaceFlag)
        assertEquals(1, result.savedCount)
        assertEquals(listOf("大学英语"), store.saved.map { it.name })
    }

    @Test
    fun reportsDuplicatesWithinDraftAndAgainstExisting() = runTest {
        val store = FakeImportStore(listOf(Course(id = 1, name = "大学英语", dayOfWeek = 2, startPeriod = 3, endPeriod = 4, weeks = "1-8,10-16双")))
        val coordinator = ImportCoordinator(store)
        val session = coordinator.prepare(draft(listOf(item("a", validA), item("a2", validA), item("b", validB))), 12)
        val entries = session.review.entries
        assertTrue(entries[0].duplicates.any { it.contains("草稿第 2 项") })
        assertTrue(entries[1].duplicates.any { it.contains("草稿第 1 项") })
        assertTrue(entries[2].duplicates.any { it.contains("已有课程") })
        assertEquals(3, session.review.duplicateCount)
        assertEquals(0, store.saveCalls)
    }

    @Test
    fun detectsConflictsBetweenTwoDraftsAndValidatesPeriods() = runTest {
        val store = FakeImportStore()
        val coordinator = ImportCoordinator(store)
        val other = validA.copy(name = "线性代数")
        val outOfRange = validA.copy(name = "超范围", dayOfWeek = 2, startPeriod = 12, endPeriod = 13)
        val session = coordinator.prepare(draft(listOf(item("a", validA), item("b", other), item("c", outOfRange))), 12)
        val entries = session.review.entries
        assertTrue(entries[0].conflicts.any { it.contains("线性代数") })
        assertTrue(entries[1].conflicts.any { it.contains("高等数学") })
        assertFalse(entries[2].valid)
        assertTrue(entries[2].errors.any { it.contains("结束节次") })
    }

    @Test
    fun lineParserKeepsUnrecognizedLinesAsIssues() {
        val draft = CourseLineParser.parse(
            """
            # 课程名|星期|节次|周次|教师|教室|备注
            高等数学|周一|1-2节|1-16周|张老师|A101|带计算器
            坏行只有两列
            英语|星期八|2节|abc
            """.trimIndent(),
        )
        assertEquals(2, draft.courses.size)
        assertEquals(1, draft.issues.size)
        assertEquals("高等数学", draft.courses[0].course.name)
        assertEquals("带计算器", draft.courses[0].course.note)
        assertEquals(0, draft.courses[1].course.dayOfWeek)
        val review = ImportReviewer.review(draft, emptyList(), 12)
        assertEquals(1, review.validEntries.size)
        assertTrue(review.entries[1].errors.any { it.contains("星期无效") })
        assertTrue(review.entries[1].errors.any { it.contains("周次") })
    }
}
