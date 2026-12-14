package com.nuvio.tv.core.auth

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.SecureRandom
import java.time.LocalDate
import java.time.Period

@Serializable
data class PersistedAdultVerification(
    val userId: String,
    val verificationHash: String,
    val verifiedAtEpochMs: Long,
    val adultAddonsEnabled: Boolean = true
)

sealed class CpfAgeValidationResult {
    data class Valid(
        val ageYears: Int,
        val verificationHash: String
    ) : CpfAgeValidationResult()

    data class Invalid(val reason: String) : CpfAgeValidationResult()
}

/**
 * Validates Brazilian CPF (official Receita Federal Modulo-11 check digits)
 * and real calendar birth date (day/month/year >= 18 years old),
 * producing only an irreversible salted SHA-256 digest so the raw CPF is never stored or logged.
 */
object CpfAgeValidator {

    private val secureRandom = SecureRandom()

    fun isValidCpfDigits(rawCpf: String): Boolean {
        val digits = rawCpf.filter { it.isDigit() }
        if (digits.length != 11) return false
        if (digits.all { it == digits[0] }) return false

        var sum1 = 0
        for (i in 0 until 9) {
            sum1 += (digits[i] - '0') * (10 - i)
        }
        val rem1 = (sum1 * 10) % 11
        val dv1 = if (rem1 == 10) 0 else rem1
        if (dv1 != (digits[9] - '0')) return false

        var sum2 = 0
        for (i in 0 until 10) {
            sum2 += (digits[i] - '0') * (11 - i)
        }
        val rem2 = (sum2 * 10) % 11
        val dv2 = if (rem2 == 10) 0 else rem2
        return dv2 == (digits[10] - '0')
    }

    fun validate(
        userId: String,
        rawCpf: String,
        dayInput: String,
        monthInput: String,
        yearInput: String,
        today: LocalDate = LocalDate.now()
    ): CpfAgeValidationResult {
        val digits = rawCpf.filter { it.isDigit() }
        if (!isValidCpfDigits(digits)) {
            return CpfAgeValidationResult.Invalid("CPF inválido. Verifique os 11 números digitados.")
        }

        val day = dayInput.trim().toIntOrNull()
        val month = monthInput.trim().toIntOrNull()
        val year = yearInput.trim().toIntOrNull()
        if (day == null || month == null || year == null) {
            return CpfAgeValidationResult.Invalid("Informe dia, mês e ano de nascimento completos.")
        }
        if (year < 1900 || year > today.year) {
            return CpfAgeValidationResult.Invalid("Ano de nascimento inválido.")
        }

        val birthDate = runCatching { LocalDate.of(year, month, day) }.getOrNull()
            ?: return CpfAgeValidationResult.Invalid("Data de nascimento inválida no calendário.")

        if (birthDate.isAfter(today)) {
            return CpfAgeValidationResult.Invalid("Data de nascimento não pode estar no futuro.")
        }

        val age = Period.between(birthDate, today).years
        if (age < 18) {
            return CpfAgeValidationResult.Invalid("Acesso bloqueado: conteúdo +18 exclusivo para maiores de 18 anos.")
        }

        val saltBytes = ByteArray(16)
        secureRandom.nextBytes(saltBytes)
        val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
        val hash = CineAuthStorage.sha256Hex("cine_adult_v1:${userId.trim()}:$saltHex:$digits:$birthDate")

        return CpfAgeValidationResult.Valid(
            ageYears = age,
            verificationHash = hash
        )
    }
}

/**
 * Central gate that protects all +18 reward addons across the entire app (Home, Catalogs,
 * Search, Discover, and Streams). Nothing from these addons is ever surfaced unless:
 * 1) Active session has 50% OFF / VIP rewards unlocked, AND
 * 2) User completed CPF + 18+ birth-date verification for this exact userId, AND
 * 3) Adult addons toggle is currently enabled.
 */
object AdultContentGate {
    private const val KEY_ADULT_VERIFICATION = "cine_adult_verification_v1"

    val ADULT_ADDON_URLS: List<String> = listOf(
        "https://midnight.stravo.site/local:ptbr/manifest.json",
        "https://xprn.notorrent2.workers.dev/manifest.json",
        "https://asa.00696900.xyz/OOR66kKK-E9wy7jg5lAcsWH4N01WVd6vwziEq1al5nlUp84gTkbvQ7Z23OttOfl-Qx8r7N_zOXACk6wQ22OBNW0iPZZefEQQe2mvaLvdbQDaOFlQa_sOc2geSdlRToSz0J3XUVq7EFtiV4pC2IEbhPT-4Luyovdj71gGm4Nx3qLk6DNPdhHFFCYZxt5DkzDQ2e8SILzg5Elnv-pt2obQj4jR_LeE-cllV5g6PZfukKi_fjh-PhfN5CxeN3ruILtB1_la_DsiZnaaTBltpgJd-2ixKcstYJeHC1YWp015FBaANl2sfEC1LvfXvZlsrMsMYMu113S-8HlZgorEpzaoTbRiiZ84wGTMFEj5Ls4Jhq0zC7ab/manifest.json"
    )

    private val adultHosts: Set<String> = setOf(
        "midnight.stravo.site",
        "xprn.notorrent2.workers.dev",
        "asa.00696900.xyz"
    )

    private val canonicalAdultUrls: Set<String> = ADULT_ADDON_URLS.map { normalizeAddonUrl(it) }.toSet()

    private val json = Json { ignoreUnknownKeys = true }

    private val _verificationFlow = MutableStateFlow<PersistedAdultVerification?>(null)
    val verificationFlow: StateFlow<PersistedAdultVerification?> = _verificationFlow.asStateFlow()

    private val _adultAddonsUnlockedFlow = MutableStateFlow(false)
    val adultAddonsUnlockedFlow: StateFlow<Boolean> = _adultAddonsUnlockedFlow.asStateFlow()

    fun normalizeAddonUrl(url: String): String {
        val trimmed = url.trim().trimEnd('/')
        val queryStart = trimmed.indexOf('?')
        val path = if (queryStart >= 0) trimmed.substring(0, queryStart) else trimmed
        val query = if (queryStart >= 0) trimmed.substring(queryStart) else ""
        val cleanPath = if (path.endsWith("/manifest.json", ignoreCase = true)) {
            path.dropLast("/manifest.json".length).trimEnd('/')
        } else {
            path.trimEnd('/')
        }
        return (cleanPath + query).lowercase()
    }

    fun isAdultAddonUrl(url: String): Boolean {
        val normalized = normalizeAddonUrl(url)
        if (normalized in canonicalAdultUrls) return true
        val host = normalized
            .substringAfter("://", "")
            .substringBefore('/')
            .substringBefore(':')
        return host in adultHosts
    }

    fun refreshState(session: SavedHostSession? = CineSessionPersistence.hostSessionFlow.value) {
        val stored = loadStoredVerification()
        _verificationFlow.value = stored
        _adultAddonsUnlockedFlow.value = computeUnlocked(session, stored)
    }

    fun computeUnlocked(
        session: SavedHostSession?,
        verification: PersistedAdultVerification?
    ): Boolean {
        if (session == null || !session.hasReferralVipRewards) return false
        if (verification == null) return false
        return verification.adultAddonsEnabled &&
            verification.userId == session.userId &&
            verification.verificationHash.isNotBlank()
    }

    fun isVerifiedForUser(userId: String?): Boolean {
        if (userId.isNullOrBlank()) return false
        val stored = _verificationFlow.value ?: loadStoredVerification()
        return stored != null && stored.userId == userId && stored.verificationHash.isNotBlank()
    }

    fun saveVerified(userId: String, verificationHash: String, enabled: Boolean = true) {
        val record = PersistedAdultVerification(
            userId = userId.trim(),
            verificationHash = verificationHash,
            verifiedAtEpochMs = System.currentTimeMillis(),
            adultAddonsEnabled = enabled
        )
        runCatching {
            CineAuthStorage.saveValue(KEY_ADULT_VERIFICATION, json.encodeToString(record))
        }
        _verificationFlow.value = record
        _adultAddonsUnlockedFlow.value = computeUnlocked(CineSessionPersistence.hostSessionFlow.value, record)
    }

    fun setAdultAddonsEnabled(enabled: Boolean) {
        val current = _verificationFlow.value ?: loadStoredVerification() ?: return
        val updated = current.copy(adultAddonsEnabled = enabled)
        runCatching {
            CineAuthStorage.saveValue(KEY_ADULT_VERIFICATION, json.encodeToString(updated))
        }
        _verificationFlow.value = updated
        _adultAddonsUnlockedFlow.value = computeUnlocked(CineSessionPersistence.hostSessionFlow.value, updated)
    }

    fun clearVerification() {
        CineAuthStorage.saveValue(KEY_ADULT_VERIFICATION, null)
        _verificationFlow.value = null
        _adultAddonsUnlockedFlow.value = false
    }

    private fun loadStoredVerification(): PersistedAdultVerification? {
        val raw = CineAuthStorage.loadValue(KEY_ADULT_VERIFICATION).orEmpty().trim()
        if (raw.isEmpty()) return null
        return runCatching { json.decodeFromString<PersistedAdultVerification>(raw) }
            .getOrNull()
            ?.takeIf { it.userId.isNotBlank() && it.verificationHash.isNotBlank() }
    }
}
