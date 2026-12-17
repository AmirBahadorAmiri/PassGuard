package ir.amirbahadoramiri.passguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordGeneratorTest {

    @Test
    fun generatedPasswordHasEveryCharacterClass() {
        repeat(50) {
            val password = PasswordGenerator.generate(20)
            assertEquals(20, password.length)
            assertTrue(password.any { it.isUpperCase() })
            assertTrue(password.any { it.isLowerCase() })
            assertTrue(password.any { it.isDigit() })
            assertTrue(password.any { !it.isLetterOrDigit() })
        }
    }

    @Test
    fun lengthIsClampedToSupportedRange() {
        assertEquals(PasswordGenerator.MIN_LENGTH, PasswordGenerator.generate(1).length)
        assertEquals(PasswordGenerator.MAX_LENGTH, PasswordGenerator.generate(500).length)
    }

    @Test
    fun disabledClassesNeverAppear() {
        repeat(50) {
            val password = PasswordGenerator.generate(
                20,
                PasswordGenerator.Options(upper = false, lower = true, digits = false, symbols = false)
            )
            assertEquals(20, password.length)
            assertTrue(password.all { it.isLowerCase() })
        }
    }
}
