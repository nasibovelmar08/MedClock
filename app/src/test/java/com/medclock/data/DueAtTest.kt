package com.medclock.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

/** Which medicines share one reminder. */
class DueAtTest {
    private val date: LocalDate = LocalDate.of(2027, 1, 11) // Monday

    private fun at(h: Int, m: Int = 0): Long = Travel.timeline.resolve(date.atTime(LocalTime.of(h, m)))

    private fun med(id: Long, times: String) =
        Medicine(id = id, name = "M$id", times = times, startDate = date.minusDays(5).toEpochDay(), createdAt = 0)

    private fun due(time: Long, vararg m: Medicine) = Doses.dueAt(m.toList(), time).map { it.id }

    @Test
    fun sameTimeGoesTogether() {
        assertEquals(listOf(1L, 2L), due(at(8), med(1, "08:00,20:00"), med(2, "08:00"), med(3, "08:01")))
        assertEquals(listOf(1L), due(at(20), med(1, "08:00,20:00"), med(2, "08:00")))
    }

    @Test
    fun differentKindsOfScheduleGoTogether() {
        val interval = med(2, "").copy(scheduleType = Medicine.TYPE_INTERVAL, intervalStart = "04:00", intervalHours = 4)
        val ownDays = med(3, "10:00").copy(dayTimes = "0=08:00")
        assertEquals(listOf(1L, 2L, 3L), due(at(8), med(1, "08:00"), interval, ownDays))
    }

    @Test
    fun onlyMedicinesPlannedForThatDay() {
        val archived = med(1, "08:00").copy(archivedAt = 1)
        val asNeeded = med(2, "08:00").copy(asNeeded = true)
        val finished = med(3, "08:00").copy(endDate = date.minusDays(1).toEpochDay())
        val otherDay = med(4, "08:00").copy(daysMask = 0b0000010)
        val addedLater = med(5, "08:00").copy(createdAt = at(9))
        assertEquals(emptyList<Long>(), due(at(8), archived, asNeeded, finished, otherDay, addedLater))
    }
}
