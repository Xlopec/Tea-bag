/*
 * MIT License
 *
 * Copyright (c) 2022. Maksym Oliinyk.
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

package io.github.xlopec.reader.app

import io.github.xlopec.reader.app.feature.article.list.ArticlesLoadable
import io.github.xlopec.reader.app.feature.article.list.ArticlesState
import io.github.xlopec.reader.app.feature.article.list.LoadArticles
import io.github.xlopec.reader.app.feature.navigation.Tab
import io.github.xlopec.reader.app.model.Article
import io.github.xlopec.reader.app.model.Description
import io.github.xlopec.reader.app.model.Filter
import io.github.xlopec.reader.app.model.FilterType
import io.github.xlopec.reader.app.model.Query
import io.github.xlopec.reader.app.model.Title
import io.github.xlopec.reader.app.model.UrlFor
import io.github.xlopec.tea.async.Paginatable
import io.github.xlopec.tea.navigation.stackOf
import kotlinx.collections.immutable.persistentListOf
import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals

// No app type is annotated, the generated encoders still show the debugger every value with its type
internal class AppEncodersTest {

    private val encoders = appEncoders()

    private val article = Article(
        url = UrlFor("http://www.google.com"),
        title = Title("test"),
        author = null,
        description = Description("description"),
        urlToImage = null,
        published = LocalDateTime(2026, 10, 28, 12, 0),
        isFavorite = false,
        source = null,
    )

    private val state = AppState(
        screens = stackOf(
            ArticlesState(
                tab = Tab.Feed,
                filter = Filter(type = FilterType.Regular, query = Query.of("android")),
                loadable = ArticlesLoadable(data = persistentListOf(article), hasMore = false, state = Paginatable.Idle),
            ),
        ),
        settings = Settings(
            userDarkModeEnabled = true,
            systemDarkModeEnabled = false,
            syncWithSystemDarkModeEnabled = false,
        ),
    )

    @Test
    fun `state is encoded with the properties and type names of the app's classes`() {
        val encoded = encoders.state(state).jsonObject

        assertEquals("$App.AppState", encoded.type)
        assertEquals("$App.Settings", encoded.getValue("settings").type)
        assertEquals("true", encoded.getValue("settings").jsonObject.getValue("userDarkModeEnabled").jsonPrimitive.content)

        val screen = encoded.getValue("screens").jsonArray.single()

        assertEquals("$App.feature.article.list.ArticlesState", screen.type)

        val encodedArticle = screen.jsonObject.getValue("loadable").jsonObject.getValue("data").jsonArray.single()

        assertEquals("$App.model.Article", encodedArticle.type)
        assertEquals("$App.model.Title", encodedArticle.jsonObject.getValue("title").type)
    }

    @Test
    fun `messages are encoded with their type names and values of other libraries as their string representation`() {
        val message = encoders.message(LoadArticles(state.screens.first().id))

        assertEquals("$App.feature.article.list.LoadArticles", message.type)

        val published = encoders.state(state).jsonObject.getValue("screens").jsonArray.single().jsonObject
            .getValue("loadable").jsonObject.getValue("data").jsonArray.single().jsonObject.getValue("published")

        assertEquals("LocalDateTime", published.type)
        assertEquals("2026-10-28T12:00", published.jsonObject.getValue("value").jsonPrimitive.content)
    }
}

private const val App = "io.github.xlopec.reader.app"

private val JsonElement.type: String
    get() = jsonObject.getValue("@type").jsonPrimitive.content
