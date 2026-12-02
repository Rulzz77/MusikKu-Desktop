package id.musikku.desktop.search

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MusicMoodGenreParserTest {
    @Test
    fun parsesServerDefinedMoodAndGenreSections() {
        val response = Json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "gridRenderer": {
                              "header": {"gridHeaderRenderer": {"title": {"runs": [{"text": "Genres"}]}}},
                              "items": [
                                {"musicNavigationButtonRenderer": {
                                  "buttonText": {"runs": [{"text": "Pop Indonesia"}]},
                                  "clickCommand": {"browseEndpoint": {"browseId": "FEmusic_genre_pop", "params": "pop-params"}}
                                }},
                                {"musicNavigationButtonRenderer": {
                                  "buttonText": {"runs": [{"text": "Jazz"}]},
                                  "navigationEndpoint": {"browseEndpoint": {"browseId": "FEmusic_genre_jazz"}}
                                }}
                              ]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val sections = MusicSearchParser.parseMoodAndGenres(response)

        assertEquals(1, sections.size)
        assertEquals("Genres", sections.single().title)
        assertEquals(listOf("Pop Indonesia", "Jazz"), sections.single().items.map { it.title })
        assertEquals("FEmusic_genre_pop", sections.single().items.first().browseId)
        assertEquals("pop-params", sections.single().items.first().params)
        assertNull(sections.single().items.last().params)
    }

    @Test
    fun removesForYouAndEarlierDuplicateShortcutSections() {
        val response = Json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {"gridRenderer": {
                              "header": {"gridHeaderRenderer": {"title": {"runs": [{"text": "For you"}]}}},
                              "items": [{"musicNavigationButtonRenderer": {
                                "buttonText": {"runs": [{"text": "Pop"}]},
                                "clickCommand": {"browseEndpoint": {"browseId": "browse-pop"}}
                              }}]
                            }},
                            {"gridRenderer": {
                              "header": {"gridHeaderRenderer": {"title": {"runs": [{"text": "Genres"}]}}},
                              "items": [
                                {"musicNavigationButtonRenderer": {
                                  "buttonText": {"runs": [{"text": "Pop"}]},
                                  "clickCommand": {"browseEndpoint": {"browseId": "browse-pop"}}
                                }},
                                {"musicNavigationButtonRenderer": {
                                  "buttonText": {"runs": [{"text": "Rock"}]},
                                  "clickCommand": {"browseEndpoint": {"browseId": "browse-rock"}}
                                }}
                              ]
                            }}
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        val sections = MusicSearchParser.parseMoodAndGenres(response)

        assertEquals(listOf("Genres"), sections.map { it.title })
        assertEquals(listOf("Pop", "Rock"), sections.single().items.map { it.title })
    }

    @Test
    fun ignoresSectionsWithoutUsableButtons() {
        val response = Json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {"gridRenderer": {
                              "header": {"gridHeaderRenderer": {"title": {"runs": [{"text": "Empty"}]}}},
                              "items": []
                            }},
                            {"musicShelfRenderer": {}}
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent(),
        ).jsonObject

        assertEquals(emptyList(), MusicSearchParser.parseMoodAndGenres(response))
    }
}
