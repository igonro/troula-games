package io.github.igonro.troulagames

import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AvatarTest {
    private val sprites = Sprites.get(RuntimeEnvironment.getApplication())

    /** Cada opción tiene su dibujo y no usa colores que no existen. */
    @Test
    fun everyOptionCanBeDrawn() {
        val plain = Avatar.parse("0".repeat(Avatar.random().code.length))!!
        for (feature in Feature.entries) for (value in feature.options) for (facing in Facing.entries) for (pose in Pose.entries) {
            val image = sprites.avatar(plain.with(feature, value), facing, pose)
            assertEquals(SPRITE_WIDTH, image.width)
        }
    }

    @Test
    fun codesFromOutsideAreChecked() {
        repeat(50) { Avatar.random().let { assertEquals(it, Avatar.parse(it.code)) } }
        val avatar = Avatar.random()
        listOf("", "0", avatar.code + "0", avatar.with(Feature.LEGS, 9).code, avatar.code.dropLast(74 - 10) + "zzzzzz" + avatar.code.drop(16), "ñ".repeat(avatar.code.length)).forEach { assertNull(it, Avatar.parse(it)) }
        assertEquals(Avatar.of("Ana"), Avatar.of("Ana"))
        assertNotEquals(Avatar.of("Ana"), Avatar.of("Leo"))
    }

    /** Quien ya tenía personaje lo conserva. */
    @Test
    fun oldCodesAreConverted() {
        val avatar = Avatar.parse("3a5120012543201600")!!
        assertEquals(3, avatar[Feature.SKIN])
        assertEquals(10, avatar[Feature.HAIR])
        assertEquals(HairColors[5], avatar.color(Feature.HAIR_COLOR))
        assertEquals(avatar.color(Feature.HAIR_COLOR), avatar.color(Feature.BEARD_COLOR))
        assertEquals(avatar, Avatar.parse(avatar.code))
    }

    @Test
    fun charactersAreSavedOnlyOnce() {
        val examples = exampleCharacters(RuntimeEnvironment.getApplication())
        assertEquals(16, examples.size)
        assertEquals(16, examples.distinctBy { it.look.visible }.size)
        assertEquals(examples, readCharacters(writeCharacters(examples)))
        // El color de lo que no se lleva no los hace distintos.
        val bare = examples.first().look.with(Feature.HAT, 0)
        val list = listOf(Character("Ana", bare))
        assertEquals("Ana", list.like(bare.with(Feature.HAT_COLOR, 0x123456))?.name)
        assertNull(list.like(bare.with(Feature.TOP_COLOR, 0x123456)))
        assertEquals(17, list.adding(examples).adding(examples).size)
        assertNull(readCharacters("[]"))
        assertNull(readCharacters("""{"type":"otra cosa","characters":[]}"""))
        assertEquals(emptyList<Character>(), readCharacters("""{"type":"troula-characters","characters":[{"name":"X","look":"no"},7]}"""))
    }

    @Test
    fun aCharacterFitsInALink() {
        for (name in listOf("Uxía", "Ana López", "A. (b)_c-d/e%#", "ñ")) {
            val one = Character(name, Avatar.of(name))
            val message = "Mira este personaje: $name\n${one.link}"
            assertTrue(one.link, Regex("https://igonro\\.github\\.io/troula-games/p/#[A-Za-z0-9%]+\\.[0-9a-z]+").matches(one.link))
            assertEquals(one, readLinkCode(findLinkCode(message)!!))
            assertEquals(one, readLinkCode(findLinkCode("troula://personaje/${one.linkCode}")!!))
            // Ni es una sala ni una sala es un personaje.
            assertNull(parseInvitation(message))
        }
        assertNull(findLinkCode(Invitation(newRoomCode()).link()))
        val one = Character("Ana", Avatar.of("Ana"))
        assertNull(readLinkCode(one.linkCode.dropLast(3)))
        assertNull(readLinkCode(""))
        assertEquals("?", readLinkCode("." + one.look.code)?.name)
    }

    /** La página de los enlaces pinta los personajes con el código y los dibujos de la aplicación. */
    @Test
    fun theLinkPageKnowsEveryCharacter() {
        val page = webFile(RuntimeEnvironment.getApplication(), "/")!!.bytes.decodeToString()
        val looks = JSONObject(page.substringAfter("pixels } = ").substringBefore('\n')).getJSONObject("looks")
        listOf("groups", "old").forEach(looks::remove)
        // De frente y sin lo que es del mapa.
        val parts = Regex("(hair|legs|top|head|mark|mouth|beard|eyes|glasses|ear|hat)\\d*\\.down.*")
        looks.put("drawings", looks.getString("drawings").lines().filter(parts::matches).joinToString("\n"))
        val code = page.lines().first { it.startsWith("const mix = ") } + "\n\n" +
            page.substring(page.indexOf("// ——— Personajes: "), page.indexOf("// ——— Hasta aquí lo usa también"))
        val expected = "// Sale de web.html. Si cambia, actualízalo con: TROULA_ACTUALIZAR=1 ./gradlew testDebugUnitTest --tests '*.AvatarTest'\n'use strict'\nconst looks = $looks\n$code"
        val file = File("../online/public/p/personajes.js")
        if (System.getenv("TROULA_ACTUALIZAR") != null) file.writeText(expected)
        assertTrue("La página de los enlaces no tiene los últimos personajes. ${expected.lines().first().drop(3)}", file.readText() == expected)
    }

    @Test
    fun profilesFromOutsideAreCleaned() {
        assertEquals("troula", cleanHandle(" https://x.com/troula?s=20 "))
        assertEquals("troula", cleanHandle("@troula"))
        assertEquals("", cleanHandle("no vale"))
        assertEquals("Ana López", cleanName("  Ana\n\u202e  López "))
        // Sin emojis, pero con todo lo que puede llevar un nombre.
        assertEquals("Lola", cleanName("🤖 Lola ❤️👩🏽‍🚀🇪🇸"))
        assertEquals("1", cleanName("1️⃣"))
        assertEquals("", cleanName("🎉🎉"))
        listOf("Xoán", "Begoña", "Mª José", "Núria Güell-Puig", "O'Neill", "Jose\u0301", "Ana 2").forEach { assertEquals(it, cleanName(it)) }
        val profile = Profile.from(JSONObject().put("name", " ").put("avatar", "x").put("x", "javascript:").put("photo", "A".repeat(MAX_PHOTO_LENGTH + 1)))
        assertEquals(Profile("?", Avatar.of("?")), profile)
    }
}
