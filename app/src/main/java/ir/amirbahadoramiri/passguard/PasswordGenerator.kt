package ir.amirbahadoramiri.passguard

import java.security.SecureRandom

/** Generates a random password containing at least one character from every enabled class. */
object PasswordGenerator {

    const val MIN_LENGTH = 8
    const val MAX_LENGTH = 64

    private const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "0123456789"
    private const val SYMBOLS = "!@#\$%^&*()-_=+[]{};:,.<>?/"

    data class Options(
        val upper: Boolean = true,
        val lower: Boolean = true,
        val digits: Boolean = true,
        val symbols: Boolean = true
    )

    private val random = SecureRandom()

    fun generate(length: Int, options: Options = Options()): String {
        val pools = listOfNotNull(
            UPPER.takeIf { options.upper },
            LOWER.takeIf { options.lower },
            DIGITS.takeIf { options.digits },
            SYMBOLS.takeIf { options.symbols }
        ).ifEmpty { listOf(LOWER) }
        val size = length.coerceIn(MIN_LENGTH, MAX_LENGTH)
        val all = pools.joinToString("")
        val chars = ArrayList<Char>(size)
        pools.forEach { chars += pick(it) }
        repeat(size - chars.size) { chars += pick(all) }
        java.util.Collections.shuffle(chars, random)
        return chars.joinToString("")
    }

    private fun pick(chars: String): Char = chars[random.nextInt(chars.length)]
}
