package com.pooks.app.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {

    @Test
    fun `isValidIndiaMobileNumber accepts 10-digit numbers starting with 6 to 9`() {
        assertTrue(AuthRepository.isValidIndiaMobileNumber("9876543210"))
        assertTrue(AuthRepository.isValidIndiaMobileNumber("6123456789"))
        assertTrue(AuthRepository.isValidIndiaMobileNumber("7000000000"))
        assertTrue(AuthRepository.isValidIndiaMobileNumber("8999999999"))
    }

    @Test
    fun `isValidIndiaMobileNumber rejects wrong length or invalid starting digit`() {
        assertFalse(AuthRepository.isValidIndiaMobileNumber(""))
        assertFalse(AuthRepository.isValidIndiaMobileNumber("987654321"))
        assertFalse(AuthRepository.isValidIndiaMobileNumber("98765432101"))
        assertFalse(AuthRepository.isValidIndiaMobileNumber("5876543210"))
        assertFalse(AuthRepository.isValidIndiaMobileNumber("1234567890"))
    }
}
