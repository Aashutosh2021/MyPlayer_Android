package com.myplayer.app.data.online

import com.myplayer.app.security.StringEncryptionManager
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InnertubeSearchParserTest {

    private fun createApi(): InnertubeApi {
        return InnertubeApi(OkHttpClient(), StringEncryptionManager())
    }

    @Test
    fun parseSearchResponse_skipsArtistsShelfAndExtractsSongsFromLaterShelf() {
        val json = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {
                              "musicShelfRenderer": {
                                "title": { "runs": [{ "text": "Artists" }] },
                                "contents": [{
                                  "musicResponsiveListItemRenderer": {
                                    "flexColumns": [
                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Kumar Sanu" }] } } }
                                    ]
                                  }
                                }]
                              }
                            },
                            {
                              "musicShelfRenderer": {
                                "title": { "runs": [{ "text": "Songs" }] },
                                "contents": [{
                                  "musicResponsiveListItemRenderer": {
                                    "playlistItemData": { "videoId": "abc123DEF45" },
                                    "flexColumns": [
                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Tujhe Dekha To" }] } } },
                                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [
                                        { "text": "Song" },
                                        { "text": " • " },
                                        { "text": "Kumar Sanu" },
                                        { "text": " • " },
                                        { "text": "5:04" }
                                      ] } } }
                                    ]
                                  }
                                }]
                              }
                            }
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val page = createApi().parseSearchResponse(json)
        assertEquals(1, page.songs.size)
        assertEquals("abc123DEF45", page.songs[0].videoId)
        assertEquals("Tujhe Dekha To", page.songs[0].title)
        assertEquals("Kumar Sanu", page.songs[0].artist)
        assertEquals("5:04", page.songs[0].durationText)
    }

    @Test
    fun parseSearchResponse_extractsTopResultFromMusicCardShelfAndDeduplicates() {
        val json = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [
                            {
                              "musicCardShelfRenderer": {
                                "title": {
                                  "runs": [{
                                    "text": "Thodi Der",
                                    "navigationEndpoint": { "watchEndpoint": { "videoId": "vidTop12345" } }
                                  }]
                                },
                                "subtitle": {
                                  "runs": [
                                    { "text": "Song" },
                                    { "text": " • " },
                                    { "text": "Farhan Saeed" },
                                    { "text": " • " },
                                    { "text": "4:56" }
                                  ]
                                }
                              }
                            },
                            {
                              "musicShelfRenderer": {
                                "contents": [
                                  {
                                    "musicResponsiveListItemRenderer": {
                                      "flexColumns": [
                                        {
                                          "musicResponsiveListItemFlexColumnRenderer": {
                                            "text": {
                                              "runs": [{
                                                "text": "Thodi Der",
                                                "navigationEndpoint": { "watchEndpoint": { "videoId": "vidTop12345" } }
                                              }]
                                            }
                                          }
                                        },
                                        {
                                          "musicResponsiveListItemFlexColumnRenderer": {
                                            "text": { "runs": [{ "text": "Farhan Saeed" }, { "text": " • " }, { "text": "4:56" }] }
                                          }
                                        }
                                      ]
                                    }
                                  },
                                  {
                                    "musicResponsiveListItemRenderer": {
                                      "flexColumns": [
                                        {
                                          "musicResponsiveListItemFlexColumnRenderer": {
                                            "text": {
                                              "runs": [{
                                                "text": "Phir Bhi Tumko Chaahunga",
                                                "navigationEndpoint": { "watchEndpoint": { "videoId": "vidTwo67890" } }
                                              }]
                                            }
                                          }
                                        },
                                        {
                                          "musicResponsiveListItemFlexColumnRenderer": {
                                            "text": { "runs": [{ "text": "Arijit Singh" }, { "text": " • " }, { "text": "5:51" }] }
                                          }
                                        }
                                      ]
                                    }
                                  }
                                ]
                              }
                            }
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val page = createApi().parseSearchResponse(json)
        assertEquals(2, page.songs.size)
        assertEquals("vidTop12345", page.songs[0].videoId)
        assertEquals("Farhan Saeed", page.songs[0].artist)
        assertEquals("vidTwo67890", page.songs[1].videoId)
        assertEquals("Arijit Singh", page.songs[1].artist)
    }

    @Test
    fun parseSearchResponse_handlesNoResultsMessageRendererCleanly() {
        val json = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "itemSectionRenderer": {
                              "contents": [{
                                "messageRenderer": {
                                  "text": { "runs": [{ "text": "No results for " }, { "text": "thodi der" }] }
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val page = createApi().parseSearchResponse(json)
        assertTrue(page.songs.isEmpty())
    }
}
