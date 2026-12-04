/*
 * MIT License
 *
 * Copyright (c) 2026. Maksym Oliinyk.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
 * SOFTWARE.
 */

package io.github.xlopec.tea.time.travel.encoders

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NamePatternsTest {

    @Test
    fun `a single star stands for one segment of a name`() {
        val patterns = NamePatterns("app.*Impl")

        assertTrue(patterns.matches("app.NewsApiImpl"))
        assertFalse(patterns.matches("app.network.NewsApiImpl"))
    }

    @Test
    fun `a double star stands for any number of segments`() {
        val patterns = NamePatterns("**.storage.**")

        assertTrue(patterns.matches("app.storage.ArticlesQueries"))
        assertTrue(patterns.matches("app.data.storage.Filter.Row"))
        assertFalse(patterns.matches("app.model.Storage"))
    }

    @Test
    fun `a double star segment stands for no segments too`() {
        assertTrue(NamePatterns("app.**.State").matches("app.State"))
        assertTrue(NamePatterns("**.storage.**").matches("storage.Row"))
        assertFalse(NamePatterns("app.**.State").matches("appState"))
    }

    @Test
    fun `any of comma separated patterns matches and dots match only dots`() {
        val patterns = NamePatterns(" app.Res , **Serializer")

        assertTrue(patterns.matches("app.Res"))
        assertTrue(patterns.matches("app.network.UrlSerializer"))
        assertFalse(patterns.matches("appxRes"))
        assertFalse(patterns.matches("app.Response"))
    }
}
