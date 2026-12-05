package io.freeflix.tv.data.model

import io.freeflix.tv.data.api.AddonClient
import io.freeflix.tv.data.api.LinkPollState
import io.freeflix.tv.data.api.StremioApiClient
import io.freeflix.tv.data.api.StremioJson
import io.freeflix.tv.data.prefs.PreferredLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StremioManifestParserTest {

    @Test
    fun `parses mixed string and object resources and strips manifest suffix`() {
        val rawJson = """
            {
              "result": {
                "addons": [
                  {
                    "transportUrl": "https://v3-cinemeta.strem.io/manifest.json",
                    "manifest": {
                      "id": "com.linvo.cinemeta",
                      "name": "Cinemeta",
                      "version": "3.0.14",
                      "types": ["movie", "series"],
                      "idPrefixes": ["tt"],
                      "resources": [
                        "catalog",
                        { "name": "meta", "types": ["movie", "series"], "idPrefixes": ["tt"] }
                      ],
                      "catalogs": [
                        { "type": "movie", "id": "top", "name": "Popular" },
                        {
                          "type": "movie",
                          "id": "search",
                          "name": "Search",
                          "extra": [{ "name": "search", "isRequired": true }]
                        }
                      ]
                    }
                  }
                ]
              }
            }
        """.trimIndent()

        val envelope = StremioJson.instance.decodeFromString<AddonCollectionEnvelope>(rawJson)
        val addon = envelope.result!!.addons.single()

        assertEquals("https://v3-cinemeta.strem.io", addon.baseUrl)
        assertEquals(2, addon.manifest.resources.size)
        assertTrue(addon.manifest.supportsResource("catalog", "movie", "top"))
        assertTrue(addon.manifest.supportsResource("meta", "series", "tt1234567"))
        assertFalse(addon.manifest.supportsResource("meta", "movie", "tmdb:123"))

        val popular = addon.manifest.catalogs[0]
        val searchOnly = addon.manifest.catalogs[1]
        assertFalse(popular.isSearchOnly)
        assertTrue(searchOnly.isSearchOnly)
        assertTrue(searchOnly.supportsSearch)
    }

    @Test
    fun `parses link create and login envelopes`() {
        val linkJson = """
            {"result":{"success":true,"code":"590I","link":"https://link.stremio.com/590I","qrcode":"https://link.stremio.com/qr?data=abc"}}
        """.trimIndent()
        val linkEnv = StremioJson.instance.decodeFromString<LinkCreateEnvelope>(linkJson)
        assertTrue(linkEnv.result!!.success)
        assertEquals("590I", linkEnv.result!!.code)

        val loginJson = """
            {"result":{"authKey":"secret_key_123","user":{"_id":"u1","email":"user@example.com"}}}
        """.trimIndent()
        val loginEnv = StremioJson.instance.decodeFromString<LoginEnvelope>(loginJson)
        assertEquals("secret_key_123", loginEnv.result!!.authKey)
        assertEquals("user@example.com", loginEnv.result!!.user!!.email)
    }

    @Test
    fun `parses MetaDetail director as null, string, or list and builds initialCastMembers`() {
        val nullDirectorJson = """
            {"meta":{"id":"tt0903747","type":"series","name":"Breaking Bad","cast":["Bryan Cranston","Aaron Paul"],"director":null}}
        """.trimIndent()
        val seriesMeta = StremioJson.instance.decodeFromString<MetaResponse>(nullDirectorJson).meta!!
        assertTrue(seriesMeta.director.isEmpty())
        assertEquals(listOf("Bryan Cranston", "Aaron Paul"), seriesMeta.initialCastMembers().map { it.name })

        val stringDirectorJson = """
            {"meta":{"id":"tt0133093","type":"movie","name":"The Matrix","director":"Lana Wachowski","credits_cast":[{"name":"Keanu Reeves","character":"Neo","profile_path":"/abc.jpg"}]}}
        """.trimIndent()
        val movieMeta = StremioJson.instance.decodeFromString<MetaResponse>(stringDirectorJson).meta!!
        assertEquals(listOf("Lana Wachowski"), movieMeta.director)
        val cast = movieMeta.initialCastMembers().single()
        assertEquals("Keanu Reeves", cast.name)
        assertEquals("Neo", cast.character)
        assertEquals("https://image.tmdb.org/t/p/w185/abc.jpg", cast.photoUrl)

        val arrayDirectorJson = """
            {"meta":{"id":"tt0133093","type":"movie","name":"The Matrix","director":["Lana Wachowski","Lilly Wachowski"]}}
        """.trimIndent()
        val arrayMeta = StremioJson.instance.decodeFromString<MetaResponse>(arrayDirectorJson).meta!!
        assertEquals(listOf("Lana Wachowski", "Lilly Wachowski"), arrayMeta.director)
    }

    @Test
    fun `link read treats error 101 as pending and extracts authKey when authorized`() {
        val pendingJson = """{"error":{"code":101,"message":"Invalid or expired token"}}"""
        assertEquals(LinkPollState.Pending, StremioApiClient.parseLinkReadResponse(pendingJson))

        val authorizedJson = """{"result":{"authKey":"abc123"}}"""
        assertEquals(
            LinkPollState.Authorized("abc123", null),
            StremioApiClient.parseLinkReadResponse(authorizedJson)
        )
    }

    @Test
    fun `meta detail detects french original titles cleanly`() {
        val intouchables = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt1675434","type":"movie","name":"The Intouchables","country":"France"}}"""
        ).meta!!
        assertEquals(true, intouchables.isFrenchOriginal())

        val monteCristo = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt26446278","type":"movie","name":"The Count of Monte Cristo","country":"France, Belgium"}}"""
        ).meta!!
        assertEquals(true, monteCristo.isFrenchOriginal())

        val tmdbFrench = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tmdb:1","type":"movie","name":"Anatomie","original_language":"fr"}}"""
        ).meta!!
        assertEquals(true, tmdbFrench.isFrenchOriginal())

        val fifthElementTmdb = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt0119116","type":"movie","name":"The Fifth Element","country":"France","original_language":"en"}}"""
        ).meta!!
        assertEquals(false, fifthElementTmdb.isFrenchOriginal())

        val bilingualFrenchFirst = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt1","type":"movie","name":"Film","language":"French, English"}}"""
        ).meta!!
        assertEquals(true, bilingualFrenchFirst.isFrenchOriginal())

        val bilingualEnglishFirst = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt2","type":"movie","name":"Movie","language":"English, French"}}"""
        ).meta!!
        assertEquals(false, bilingualEnglishFirst.isFrenchOriginal())

        val usCoProd = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt3","type":"movie","name":"CoProd","country":"United States, France"}}"""
        ).meta!!
        assertEquals(false, usCoProd.isFrenchOriginal())

        val emptyMeta = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt4","type":"movie","name":"Unknown"}}"""
        ).meta!!
        assertEquals(false, emptyMeta.isFrenchOriginal())
    }

    @Test
    fun `supportsResource handles multiple entries for stream across movie and series`() {
        val manifestJson = """
            {
              "id": "aiostreams.elfhosted.com",
              "name": "AIOStreams",
              "types": ["movie", "series"],
              "resources": [
                { "name": "stream", "types": ["movie"], "idPrefixes": ["tt"] },
                { "name": "stream", "types": ["series"], "idPrefixes": ["tt", "tmdb:"] }
              ]
            }
        """.trimIndent()
        val manifest = StremioJson.instance.decodeFromString<AddonManifest>(manifestJson)

        assertTrue(manifest.supportsResource("stream", "movie", "tt0133093"))
        assertFalse(manifest.supportsResource("stream", "movie", "tmdb:603"))
        assertTrue(manifest.supportsResource("stream", "series", "tt4063800:1:1"))
        assertTrue(manifest.supportsResource("stream", "series", "tmdb:12345:1:1"))
    }

    @Test
    fun `meta detail resolves canonical imdb id from tmdb backed item`() {
        val tmdbMeta = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tmdb:12345","imdb_id":"tt4063800","type":"series","name":"Le Bureau des Légendes"}}"""
        ).meta!!
        assertEquals("tt4063800", tmdbMeta.canonicalImdbId())

        val directImdb = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt4063800","type":"series","name":"Le Bureau des Légendes"}}"""
        ).meta!!
        assertEquals("tt4063800", directImdb.canonicalImdbId())
    }

    @Test
    fun `lenient stream parser tolerates malformed items flexible videoSize and null proxyHeaders`() {
        val body = """
            {
              "streams": [
                {
                  "name": "AIOStreams [AD+]",
                  "description": "Le.Bureau.S01E01.1080p.MULTI.mkv",
                  "url": "https://cdn.example.com/valid1.mkv",
                  "behaviorHints": {
                    "videoSize": "2147483648",
                    "proxyHeaders": {
                      "request": { "User-Agent": "Velvet/1.1", "Referer": null },
                      "response": null
                    }
                  }
                },
                {
                  "name": 12345,
                  "behaviorHints": "broken_object"
                },
                {
                  "name": "AIOStreams FloatSize",
                  "url": "https://cdn.example.com/valid2.mkv",
                  "behaviorHints": {
                    "videoSize": 1073741824.0
                  }
                }
              ]
            }
        """.trimIndent()

        val streams = AddonClient.parseStreamsLenient(body)
        assertEquals(2, streams.size)
        assertEquals("https://cdn.example.com/valid1.mkv", streams[0].url)
        assertEquals(2147483648L, streams[0].behaviorHints?.videoSize)
        assertEquals(mapOf("User-Agent" to "Velvet/1.1"), streams[0].behaviorHints?.proxyHeaders?.request)
        assertEquals(1073741824L, streams[1].behaviorHints?.videoSize)
    }

    @Test
    fun `meta detail extracts and prioritizes valid youtube trailer ids`() {
        val rawJson = """
            {
              "meta": {
                "id": "tt0903747",
                "type": "series",
                "name": "Breaking Bad",
                "trailers": [
                  { "source": "clip_123456", "type": "Clip" },
                  { "source": "VFkjBy2b50Q", "type": "Trailer" },
                  { "source": "bad/id?<script>", "type": "Trailer" }
                ],
                "trailerStreams": [
                  { "title": "Main Trailer", "ytId": "VFkjBy2b50Q" },
                  { "title": "Second", "ytId": "HhesaQXLuRY" }
                ]
              }
            }
        """.trimIndent()
        val meta = StremioJson.instance.decodeFromString<MetaResponse>(rawJson).meta!!
        assertEquals(
            listOf("VFkjBy2b50Q", "clip_123456", "HhesaQXLuRY"),
            meta.trailerYoutubeIds()
        )
    }

    @Test
    fun `meta detail detects original language for english spanish and french`() {
        val usShow = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt0903747","type":"series","name":"Breaking Bad","country":"United States"}}"""
        ).meta!!
        assertTrue(usShow.isOriginalLanguage(PreferredLanguage.ENGLISH))
        assertFalse(usShow.isOriginalLanguage(PreferredLanguage.FRENCH))

        val spanishShow = StremioJson.instance.decodeFromString<MetaResponse>(
            """{"meta":{"id":"tt6468322","type":"series","name":"La Casa de Papel","country":"Spain"}}"""
        ).meta!!
        assertTrue(spanishShow.isOriginalLanguage(PreferredLanguage.SPANISH))
        assertFalse(spanishShow.isOriginalLanguage(PreferredLanguage.ENGLISH))
    }
}
