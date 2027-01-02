package com.example.data

import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.data.auth.AuthRepository
import com.example.data.auth.AuthState
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AuthErrorTest {
    private fun message(e: Exception) = (AuthRepository.describe(e) as AuthState.Error).message

    @Test
    fun `a real cancel is silent, a disguised configuration error is not`() {
        assertEquals(AuthState.Unauthenticated, AuthRepository.describe(GetCredentialCancellationException("activity is cancelled by the user.")))
        assertTrue("SHA-1" in message(GetCredentialCancellationException("[16] Account reauth failed.")))
        assertTrue("SHA-1" in message(GetCredentialCancellationException("[28444] Developer console is not set up correctly.")))
    }

    @Test
    fun `errors are explained in Vietnamese`() {
        assertTrue("tài khoản Google" in message(NoCredentialException()))
        assertTrue("kết nối mạng" in message(FirebaseNetworkException("x")))
        assertTrue("chưa được bật" in message(FirebaseAuthException("ERROR_OPERATION_NOT_ALLOWED", "x")))
        assertTrue("default_web_client_id" in message(AuthRepository.MissingClientIdException()))
    }

    @Test
    fun `without Firebase the app stays usable`() {
        assertEquals(AuthState.NotConfigured, AuthRepository(null, null).state.value)
    }
}
