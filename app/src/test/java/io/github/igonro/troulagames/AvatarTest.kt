package io.github.igonro.troulagames

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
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
        val plain = Avatar("0".repeat(Feature.entries.size))
        for (feature in Feature.entries) for (value in 0 until feature.options) for (facing in Facing.entries) for (pose in Pose.entries) {
            val image = sprites.avatar(plain.with(feature, value), facing, pose)
            assertEquals(SPRITE_WIDTH, image.width)
        }
    }

    @Test
    fun codesFromOutsideAreChecked() {
        val avatar = Avatar.random()
        assertEquals(avatar, Avatar.parse(avatar.code))
        listOf("", "0", avatar.code + "0", avatar.with(Feature.LEGS, 9).code, "ñ".repeat(avatar.code.length)).forEach { assertNull(it, Avatar.parse(it)) }
        assertEquals(Avatar.of("Ana"), Avatar.of("Ana"))
        assertNotEquals(Avatar.of("Ana"), Avatar.of("Leo"))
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
