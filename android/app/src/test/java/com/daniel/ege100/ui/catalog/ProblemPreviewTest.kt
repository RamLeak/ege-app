package com.daniel.ege100.ui.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class ProblemPreviewTest {
    @Test fun previewShowsWordsInsteadOfTheRepeatedInstruction() {
        val html = "<p>Укажите варианты ответов, в которых верно выделена буква. Запишите номера ответов.</p>" +
            "<p>&nbsp;</p><p>1)\u202F\u202FтуфлЯ</p><p>2) понЯв</p>"
        assertEquals("1) туфлЯ 2) понЯв", preview(html))
        assertEquals("Решите уравнение", preview("<p>Решите уравнение</p>"))
    }
}
