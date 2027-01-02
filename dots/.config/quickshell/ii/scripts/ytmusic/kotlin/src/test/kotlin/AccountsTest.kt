// SPDX-License-Identifier: GPL-3.0
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.json.*

/** Covers WebSession.parseAccounts: the brand-account menu parsing that feeds the
 * account switcher. No network, no InnerTube — just feed JSON and check the shape.
 */
class AccountsTest {

    @Test
    fun `lists main account first and brand accounts after with authUser indexes`() {
        val data = Json.parseToJsonElement("""
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "activeAccountHeaderRenderer": {
                                        "accountName": { "runs": [ { "text": "Krish G" } ] },
                                        "channelHandle": { "runs": [ { "text": "@krishg" } ] },
                                        "accountPhoto": { "thumbnails": [ { "url": "https://photo/main.jpg" } ] },
                                        "browseId": "UCmainid",
                                        "channelId": "UCmainid"
                                      }
                                    },
                                    {
                                      "switchAccountItemRenderer": {
                                        "title": { "runs": [ { "text": "Brand Music" } ] },
                                        "subtitle": { "runs": [ { "text": "@brandmusic" } ] },
                                        "thumbnail": { "thumbnails": [ { "url": "https://photo/brand.jpg" } ] },
                                        "browseId": "UCbrandid",
                                        "channelId": "UCbrandid"
                                      }
                                    },
                                    {
                                      "switchAccountItemRenderer": {
                                        "title": { "runs": [ { "text": "Dev Brand" } ] },
                                        "subtitle": { "runs": [ { "text": "@devbrand" } ] },
                                        "thumbnail": { "thumbnails": [ { "url": "https://photo/dev.jpg" } ] },
                                        "browseId": "UCdevid",
                                        "channelId": "UCdevid"
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent())

        val result = parseAccounts(data)

        assertEquals("UCmainid", result.field("active").str())

        val accounts = result.field("accounts").list()
        assertEquals(3, accounts.size)

        // Main account comes first, flagged active, authUser "0".
        val main = accounts[0]
        assertEquals("UCmainid", main.field("id").str())
        assertEquals("Krish G", main.field("name").str())
        assertEquals("@krishg", main.field("handle").str())
        assertEquals("https://photo/main.jpg", main.field("photoUrl").str())
        assertEquals(true, main.field("active")?.jsonPrimitive?.boolean)
        assertEquals("0", main.field("authUser").str())

        // Brand accounts follow, not active, authUser "1", "2" ...
        val brand1 = accounts[1]
        assertEquals("UCbrandid", brand1.field("id").str())
        assertEquals("Brand Music", brand1.field("name").str())
        assertEquals("@brandmusic", brand1.field("handle").str())
        assertEquals("https://photo/brand.jpg", brand1.field("photoUrl").str())
        assertEquals(false, brand1.field("active")?.jsonPrimitive?.boolean)
        assertEquals("1", brand1.field("authUser").str())

        val brand2 = accounts[2]
        assertEquals("UCdevid", brand2.field("id").str())
        assertEquals("Dev Brand", brand2.field("name").str())
        assertEquals(false, brand2.field("active")?.jsonPrimitive?.boolean)
        assertEquals("2", brand2.field("authUser").str())
    }

    @Test
    fun `falls back to channelId when browseId is missing`() {
        val data = Json.parseToJsonElement("""
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "activeAccountHeaderRenderer": {
                                        "accountName": { "runs": [ { "text": "Krish G" } ] },
                                        "channelId": "UCchannelonly"
                                      }
                                    },
                                    {
                                      "switchAccountItemRenderer": {
                                        "title": { "runs": [ { "text": "Brand" } ] },
                                        "thumbnail": { "thumbnails": [] },
                                        "channelId": "UCbrandonly"
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent())

        val result = parseAccounts(data)
        val accounts = result.field("accounts").list()
        assertEquals(2, accounts.size)
        assertEquals("UCchannelonly", accounts[0].field("id").str())
        assertEquals("UCbrandonly", accounts[1].field("id").str())
        assertEquals("1", accounts[1].field("authUser").str())
    }

    @Test
    fun `skips duplicate brand entries that match the active account`() {
        val data = Json.parseToJsonElement("""
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "activeAccountHeaderRenderer": {
                                        "accountName": { "runs": [ { "text": "Krish G" } ] },
                                        "browseId": "UCmainid",
                                        "channelId": "UCmainid"
                                      }
                                    },
                                    {
                                      "switchAccountItemRenderer": {
                                        "browseId": "UCmainid",
                                        "channelId": "UCmainid"
                                      }
                                    },
                                    {
                                      "switchAccountItemRenderer": {
                                        "title": { "runs": [ { "text": "Real Brand" } ] },
                                        "browseId": "UCbrand",
                                        "channelId": "UCbrand"
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent())

        val result = parseAccounts(data)
        val accounts = result.field("accounts").list()
        assertEquals(2, accounts.size)
        assertEquals("Real Brand", accounts[1].field("name").str())
    }

    @Test
    fun `empty brand list leaves only the main account`() {
        val data = Json.parseToJsonElement("""
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "activeAccountHeaderRenderer": {
                                        "accountName": { "runs": [ { "text": "Krish G" } ] },
                                        "browseId": "UCmainid",
                                        "channelId": "UCmainid"
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent())

        val result = parseAccounts(data)
        val accounts = result.field("accounts").list()
        assertEquals(1, accounts.size)
        assertEquals("0", accounts[0].field("authUser").str())
        assertEquals(true, accounts[0].field("active")?.jsonPrimitive?.boolean)
    }

    @Test
    fun `throws when no active account header is present`() {
        val data = Json.parseToJsonElement("""{"contents":{}}""")
        val ex = assertFailsWith<MusicError> { parseAccounts(data) }
        assertEquals("web_session_unavailable", ex.code)
    }

    @Test
    fun `reads accountName and handle from runs when absent at top level`() {
        val data = Json.parseToJsonElement("""
            {
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "itemSectionRenderer": {
                                  "contents": [
                                    {
                                      "activeAccountHeaderRenderer": {
                                        "accountName": { "runs": [ { "text": "Krish G" } ] },
                                        "channelHandle": { "runs": [ { "text": "@krishg" } ] },
                                        "browseId": "UCmainid",
                                        "channelId": "UCmainid"
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent())

        val result = parseAccounts(data)
        val accounts = result.field("accounts").list()
        assertEquals(1, accounts.size)
        assertEquals("Krish G", accounts[0].field("name").str())
        assertEquals("@krishg", accounts[0].field("handle").str())
    }
}
