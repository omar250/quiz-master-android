package com.quizmaster.app

import android.content.Context

const val QUIZ_LEVELS = 92
const val QUESTIONS_PER_LEVEL = 20
const val COLORING_LEVELS = 50
const val ANSWER_SECONDS = 10
const val ANSWER_MS = ANSWER_SECONDS * 1000
const val PASS_SCORE = 10
const val DUEL_QUESTIONS = 10

data class Question(val text: String, val options: List<String>, val answer: Int)

class QuestionBank(context: Context) {
    private val byLevel: Map<Int, List<Question>> = load(context)
    private val flat: List<Question> = byLevel.toSortedMap().values.flatten()

    fun level(n: Int): List<Question> = byLevel[n].orEmpty()

    fun isReady(n: Int): Boolean = level(n).size >= QUESTIONS_PER_LEVEL

    fun all(): List<Question> = flat

    private fun load(context: Context): Map<Int, List<Question>> {
        val result = HashMap<Int, MutableList<Question>>()
        val files = context.assets.list("").orEmpty()
            .filter { it.startsWith("questions") && it.endsWith(".txt") }
            .sorted()
        for (file in files) {
            context.assets.open(file).bufferedReader(Charsets.UTF_8).useLines { lines ->
                for (raw in lines) {
                    val line = raw.trim()
                    if (line.isEmpty() || line.startsWith("#")) continue
                    val parts = line.split("|").map { it.trim() }
                    val level = parts.firstOrNull()?.toIntOrNull()
                    if (parts.size != 5 || level == null) continue
                    val list = result.getOrPut(level) { mutableListOf() }
                    list.add(buildQuestion(level, list.size, parts))
                }
            }
        }
        return result
    }

    private fun buildQuestion(level: Int, index: Int, parts: List<String>): Question {
        val correctPosition = (level + index * 2) % 3
        var nextWrong = 3
        val options = List(3) { if (it == correctPosition) parts[2] else parts[nextWrong++] }
        return Question(parts[1], options, correctPosition)
    }
}

class Progress(context: Context) {
    private val prefs = context.getSharedPreferences("quizmaster", Context.MODE_PRIVATE)

    var playerName: String
        get() = prefs.getString("name", "") ?: ""
        set(value) = prefs.edit().putString("name", value).apply()

    fun quizBest(level: Int): Int = prefs.getInt("quiz_$level", -1)

    fun saveQuiz(level: Int, score: Int) {
        if (score > quizBest(level)) prefs.edit().putInt("quiz_$level", score).apply()
    }

    fun isQuizUnlocked(level: Int): Boolean = level == 1 || quizBest(level - 1) >= PASS_SCORE

    fun coloringDone(level: Int): Boolean = prefs.getBoolean("color_$level", false)

    fun setColoringDone(level: Int) = prefs.edit().putBoolean("color_$level", true).apply()

    fun picturesBest(): Int = prefs.getInt("pics_best", 0)

    fun savePictures(score: Int) {
        if (score > picturesBest()) prefs.edit().putInt("pics_best", score).apply()
    }
}
