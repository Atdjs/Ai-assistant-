package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Jarvis", appName)
  }

  @Test
  fun `pin hashing verifies matching pin and rejects mismatch`() {
    val salt = com.example.security.CryptoManager.generateSalt()
    val hash = com.example.security.CryptoManager.hashPin("2468", salt)
    org.junit.Assert.assertTrue(com.example.security.CryptoManager.verifyPin("2468", salt, hash))
    org.junit.Assert.assertFalse(com.example.security.CryptoManager.verifyPin("0000", salt, hash))
  }
}
