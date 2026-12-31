package com.aero.launcher

import java.text.Normalizer
import java.util.Locale

object AppSearch {
    fun filter(query: String, apps: List<AppInfo>): List<AppInfo> {
        val needle = normalize(query.trim())
        if (needle.isEmpty()) return apps

        return apps.mapNotNull { app ->
            val name = normalize(app.label)
            val packageName = normalize(app.packageName)
            val score = when {
                name == needle -> 0
                name.startsWith(needle) -> 1
                name.contains(needle) -> 2
                packageName.contains(needle) -> 3
                isSubsequence(needle, name) -> 4
                hasNearWord(needle, name) -> 5
                else -> null
            }
            score?.let { app to it }
        }.sortedWith(
            compareBy<Pair<AppInfo, Int>> { it.second }
                .thenBy { normalize(it.first.label) }
        ).map { it.first }
    }

    fun normalize(value: String): String {
        val decomposed = Normalizer.normalize(value, Normalizer.Form.NFD)
        return decomposed
            .replace(ACCENT_MARKS, "")
            .lowercase(Locale.ROOT)
    }

    private fun isSubsequence(needle: String, value: String): Boolean {
        if (needle.length < 3) return false
        var needleIndex = 0
        var skipped = 0
        for (character in value) {
            if (character == needle[needleIndex]) {
                needleIndex++
                if (needleIndex == needle.length) return skipped <= needle.length
            } else if (needleIndex > 0) {
                skipped++
                if (skipped > needle.length) return false
            }
        }
        return false
    }

    private fun hasNearWord(needle: String, value: String): Boolean {
        if (needle.length < 4) return false
        return value.split(WORD_BOUNDARY)
            .filter { it.isNotEmpty() }
            .any { word -> editDistanceAtMostOne(needle, word) }
    }

    private fun editDistanceAtMostOne(left: String, right: String): Boolean {
        if (kotlin.math.abs(left.length - right.length) > 1) return false
        var leftIndex = 0
        var rightIndex = 0
        var edits = 0
        while (leftIndex < left.length && rightIndex < right.length) {
            if (left[leftIndex] == right[rightIndex]) {
                leftIndex++
                rightIndex++
            } else {
                edits++
                if (edits > 1) return false
                if (left.length >= right.length) leftIndex++
                if (right.length >= left.length) rightIndex++
            }
        }
        if (leftIndex < left.length || rightIndex < right.length) edits++
        return edits <= 1
    }

    private val ACCENT_MARKS = "\\p{M}+".toRegex()
    private val WORD_BOUNDARY = "[^\\p{L}\\p{N}]+".toRegex()
}
