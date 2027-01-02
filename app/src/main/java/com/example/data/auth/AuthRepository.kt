package com.example.data.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

sealed interface AuthState {
    data object Unauthenticated : AuthState
    data object Authenticating : AuthState
    /** [uid] is the only identifier that owns cloud data; e-mail and name are for display. */
    data class Authenticated(val uid: String, val email: String?, val displayName: String?) : AuthState
    data class Error(val message: String) : AuthState
    /** The build has no Firebase configuration; the app works, cloud features do not. */
    data object NotConfigured : AuthState
}

/** Google Sign-In through Credential Manager, exchanged for a Firebase session that survives restarts. */
class AuthRepository(
    private val auth: FirebaseAuth?,
    /** OAuth *web* client id generated from google-services.json; null when that file lacks one. */
    private val webClientId: String?
) {
    private val busy = AtomicBoolean(false)
    private val _state = MutableStateFlow(if (auth == null) AuthState.NotConfigured else auth.currentUser.toState())
    val state: StateFlow<AuthState> = _state.asStateFlow()

    val currentUid: String? get() = auth?.currentUser?.uid

    init {
        // Firebase is the source of truth, also for sign-outs it decides itself (revoked or deleted accounts).
        auth?.addAuthStateListener { changed ->
            val user = changed.currentUser
            if (user != null || _state.value is AuthState.Authenticated) _state.value = user.toState()
        }
    }

    suspend fun signIn(activity: Activity) {
        val firebase = auth ?: return
        if (!busy.compareAndSet(false, true)) return // a second tap while the account picker is opening
        try {
            _state.value = AuthState.Authenticating
            val clientId = webClientId ?: throw MissingClientIdException()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(GetSignInWithGoogleOption.Builder(clientId).build())
                .build()
            val credential = CredentialManager.create(activity).getCredential(activity, request).credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                throw UnexpectedCredentialException()
            }
            signInWithIdToken(firebase, GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } catch (e: CancellationException) {
            _state.value = firebase.currentUser.toState()
            throw e
        } catch (e: Exception) {
            _state.value = describe(e)
        } finally {
            busy.set(false)
        }
    }

    internal suspend fun signInWithIdToken(firebase: FirebaseAuth, idToken: String) {
        val user = firebase.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await().user
        _state.value = user.toState()
    }

    suspend fun signOut(context: Context) = withContext(NonCancellable) {
        auth?.signOut()
        _state.value = if (auth == null) AuthState.NotConfigured else AuthState.Unauthenticated
        // Otherwise the next sign-in would silently pick the same account again. The user is already signed
        // out at this point, so a credential provider that never answers must not keep the caller waiting.
        runCatching {
            withTimeoutOrNull(5_000L) { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        }
        Unit
    }

    /** Detects sessions revoked on the server. Being offline proves nothing, so it leaves the session alone. */
    suspend fun verifySession() {
        val user = auth?.currentUser ?: return
        try {
            user.reload().await()
        } catch (e: FirebaseAuthInvalidUserException) {
            auth.signOut()
            _state.value = AuthState.Error("Phiên đăng nhập đã hết hạn hoặc tài khoản bị vô hiệu hóa. Vui lòng đăng nhập lại.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Session check skipped: ${e::class.java.simpleName}")
        }
    }

    fun dismissError() {
        if (_state.value is AuthState.Error) _state.value = auth?.currentUser.toState()
    }

    companion object {
        private const val TAG = "Auth"

        /** What to show after a failed sign-in. A deliberate cancel is not an error. */
        internal fun describe(e: Exception): AuthState {
            Log.w(TAG, "Sign-in failed: ${e::class.java.simpleName}")
            // Play services reports a wrong signing certificate or client id as a "cancellation" whose
            // text starts with a status code, e.g. "[16] Account reauth failed." or "[28444] Developer
            // console is not set up correctly." Treating those as a cancel hid the real problem.
            val detail = e.message.orEmpty()
            val statusCode = Regex("""^\[(\d+)]""").find(detail.trim())?.groupValues?.get(1)
            val misconfigured = statusCode == "28444" || "Account reauth failed" in detail || "Developer console" in detail
            return when {
                e is MissingClientIdException || e is GetCredentialProviderConfigurationException && statusCode == null && !misconfigured ->
                    AuthState.Error(if (e is MissingClientIdException) MISSING_CLIENT else "Thiết bị cần Google Play services để đăng nhập Google.")
                misconfigured -> AuthState.Error(WRONG_CERTIFICATE)
                e is GetCredentialCancellationException -> AuthState.Unauthenticated
                e is GetCredentialInterruptedException -> AuthState.Error("Đăng nhập bị gián đoạn. Vui lòng thử lại.")
                e is NoCredentialException -> AuthState.Error("Không tìm thấy tài khoản Google trên thiết bị. Hãy thêm tài khoản trong Cài đặt của máy.")
                e is FirebaseNetworkException -> AuthState.Error("Không có kết nối mạng. Vui lòng thử lại.")
                e is FirebaseTooManyRequestsException -> AuthState.Error("Đăng nhập quá nhiều lần. Vui lòng thử lại sau ít phút.")
                e is FirebaseAuthInvalidCredentialsException || e is GoogleIdTokenParsingException || e is UnexpectedCredentialException ->
                    AuthState.Error("Google trả về thông tin đăng nhập không hợp lệ. Vui lòng thử lại.")
                e is FirebaseAuthInvalidUserException -> AuthState.Error("Tài khoản này đã bị vô hiệu hóa.")
                e is FirebaseAuthException && e.errorCode == "ERROR_OPERATION_NOT_ALLOWED" ->
                    AuthState.Error("Đăng nhập Google chưa được bật trong Firebase Authentication.")
                else -> AuthState.Error("Đăng nhập Google thất bại (${e::class.java.simpleName}). Vui lòng thử lại.")
            }
        }

        private const val MISSING_CLIENT = "Thiếu cấu hình đăng nhập Google (default_web_client_id)."
        private const val WRONG_CERTIFICATE =
            "Google từ chối ứng dụng này: chứng chỉ ký (SHA-1) chưa được đăng ký trong Firebase. Xem docs/FIREBASE_SETUP.md."

        private fun FirebaseUser?.toState(): AuthState =
            if (this == null) AuthState.Unauthenticated else AuthState.Authenticated(uid, email, displayName)
    }

    internal class MissingClientIdException : Exception()
    internal class UnexpectedCredentialException : Exception()
}
