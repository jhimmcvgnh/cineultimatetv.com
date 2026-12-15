package com.nuvio.tv.core.auth

import android.content.Context
import com.nuvio.tv.core.profile.ProfileManager
import com.nuvio.tv.core.profile.ProfileScopedCredentialStore
import com.nuvio.tv.data.local.ProfileDataStore
import com.nuvio.tv.data.local.ProfileDataStoreFactory
import com.nuvio.tv.domain.model.UserProfile
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CinePricingAndReferralPolicyTest {

    @After
    fun tearDown() {
        CineSessionPersistence.clearHostSession()
    }

    @Test
    fun `health payload parses dynamic pricing, profile caps, and configurable order bump`() {
        val client = CineAuthClient(OkHttpClient())
        val rawJson = """
            {
              "status": "online",
              "plan": {
                "id": "plano_unico_100",
                "name": "Plano Acesso Completo Cine Ultimate",
                "amount": 100,
                "formattedAmount": "R$ 100,00",
                "discountedAmount": 50,
                "formattedDiscountedAmount": "R$ 50,00",
                "discountPercent": 50,
                "standardMaxProfiles": 4,
                "vipMaxProfiles": 8
              },
              "upsell": {
                "enabled": true,
                "id": "pack_vip_extra",
                "name": "Pacote VIP & Extras Cine Ultimate",
                "badge": "OFERTA OPCIONAL NO PIX",
                "description": "Slot extra configurável",
                "amount": 19.9,
                "formattedAmount": "R$ 19,90"
              }
            }
        """.trimIndent()

        val plan = client.parseHealthResponse(rawJson)

        assertEquals("plano_unico_100", plan.id)
        assertEquals(100.0, plan.amount, 0.001)
        assertEquals("R$ 100,00", plan.formattedPrice)
        assertEquals(50.0, plan.discountedAmount, 0.001)
        assertEquals("R$ 50,00", plan.formattedDiscountedPrice)
        assertEquals(50, plan.discountPercent)
        assertEquals(4, plan.standardMaxProfiles)
        assertEquals(8, plan.vipMaxProfiles)
        assertTrue(plan.upsellEnabled)
        assertEquals("pack_vip_extra", plan.upsell.id)
        assertEquals(19.9, plan.upsell.amount, 0.001)
        assertEquals("R$ 19,90", plan.upsell.formattedAmount)
    }

    @Test
    fun `resolveHostMaxProfiles gates standard at 4 and unlocks 8 with VIP`() {
        assertEquals(4, resolveHostMaxProfiles(rawMaxProfiles = null, vipUnlocked = false))
        assertEquals(4, resolveHostMaxProfiles(rawMaxProfiles = 4, vipUnlocked = false))
        assertEquals(8, resolveHostMaxProfiles(rawMaxProfiles = null, vipUnlocked = true))
        assertEquals(8, resolveHostMaxProfiles(rawMaxProfiles = 8, vipUnlocked = true))
    }

    @Test
    fun `profile manager enforces 4 profiles standard and unlocks up to 8 profiles with VIP session`() = runTest {
        val tempDir: File = Files.createTempDirectory("cine_vip_profiles_test").toFile()
        try {
            val context = mockk<Context>(relaxed = true) {
                every { filesDir } returns tempDir
            }
            val storedProfiles = MutableStateFlow(
                (1..4).map { idx ->
                    UserProfile(id = idx, name = "Perfil $idx", avatarColorHex = "#1E88E5")
                }
            )
            val profileDataStore = mockk<ProfileDataStore>(relaxed = true) {
                every { profilesList } returns storedProfiles
                every { activeProfileId } returns flowOf(1)
                every { hasEverSelectedProfile } returns flowOf(true)
                every { rememberLastProfileEnabled } returns flowOf(false)
                every { confirmExitEnabled } returns flowOf(false)
                every { startupSplashEnabled } returns flowOf(true)
            }
            coEvery { profileDataStore.upsertProfile(any()) } answers {
                val p = firstArg<UserProfile>()
                val list = storedProfiles.value.toMutableList()
                val idx = list.indexOfFirst { it.id == p.id }
                if (idx >= 0) list[idx] = p else list.add(p)
                storedProfiles.value = list
            }
            val factory = mockk<ProfileDataStoreFactory>(relaxed = true)
            val credStore = mockk<ProfileScopedCredentialStore>(relaxed = true)

            CineSessionPersistence.saveHostSession(
                SavedHostSession(
                    userId = "user-1",
                    email = "teste@gmail.com",
                    vipUnlocked = false,
                    maxProfiles = 4
                )
            )

            val manager = ProfileManager(profileDataStore, factory, setOf(credStore), context)
            assertFalse(manager.canCreateProfile)
            assertNull(manager.createProfile("Perfil 5", "#1E88E5"))

            CineSessionPersistence.saveHostSession(
                SavedHostSession(
                    userId = "user-1",
                    email = "teste@gmail.com",
                    vipUnlocked = true,
                    maxProfiles = 8
                )
            )
            val timeoutDeadline = System.currentTimeMillis() + 2_000L
            while (manager.maxAllowedProfiles.value != 8 && System.currentTimeMillis() < timeoutDeadline) {
                kotlinx.coroutines.delay(10)
            }
            assertEquals(8, manager.maxAllowedProfiles.value)
            assertTrue(manager.canCreateProfile)

            for (idx in 5..8) {
                val created = manager.createProfile("Perfil $idx", "#1E88E5")
                assertNotNull("Expected profile $idx to be created in VIP mode", created)
            }
            assertFalse(manager.canCreateProfile)
            assertNull(manager.createProfile("Perfil 9", "#1E88E5"))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `2-month subscription plan is 29_99 for 2 months and does not accept referral discount`() {
        val sub = CineCheckoutPlanType.SUBSCRIPTION_2M
        val lifetime = CineCheckoutPlanType.LIFETIME

        assertEquals("plano_assinatura_2m", sub.id)
        assertEquals(29.99, sub.defaultAmount, 0.001)
        assertEquals(2, sub.durationMonths)
        assertFalse(sub.supportsReferralDiscount)

        assertEquals("plano_unico_100", lifetime.id)
        assertEquals(100.0, lifetime.defaultAmount, 0.001)
        assertNull(lifetime.durationMonths)
        assertTrue(lifetime.supportsReferralDiscount)
    }
}
