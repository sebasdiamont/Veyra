package com.example.sync

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.sebasdiamont.veyra.core.sync.FirebaseCloudSyncGateway
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class GoogleSignInDiagnosticsTest {

  @Test
  fun `default_web_client_id is generated from google-services json and matches Web OAuth client`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
    org.junit.Assume.assumeTrue("default_web_client_id requires app/google-services.json", resId != 0)
    val clientId = context.getString(resId)
    assertTrue(clientId.isNotBlank())
    assertTrue(clientId.endsWith(".apps.googleusercontent.com"))
  }

  @Test
  fun `genuine user cancellation keeps cancellation message while Play Services OAuth error surfaces config guidance`() {
    val userCancelled =
      GetCredentialCancellationException("activity is cancelled by the user.")
    val mappedUserCancel = FirebaseCloudSyncGateway.classifyCredentialCancellation(userCancelled)
    assertEquals("Se canceló el inicio de sesión con Google.", mappedUserCancel.message)

    val shaMismatch =
      GetCredentialCancellationException("16: [28444] Developer console is not set up correctly.")
    val mappedShaError = FirebaseCloudSyncGateway.classifyCredentialCancellation(shaMismatch)
    assertTrue(mappedShaError.message!!.contains("SHA-1/SHA-256"))
    assertTrue(mappedShaError.message!!.contains("28444"))
  }

  @Test
  fun `generic Play Services code 16 errors are not misclassified as SHA-1 mismatch and sanitize PII`() {
    val noMatchingCredential =
      GetCredentialCancellationException("16: Cannot find a matching credential.")
    val mappedGeneric = FirebaseCloudSyncGateway.classifyCredentialCancellation(noMatchingCredential)
    assertFalse(mappedGeneric.message!!.contains("SHA-1/SHA-256"))
    assertTrue(mappedGeneric.message!!.contains("16: Cannot find a matching credential."))

    val cooldown =
      GetCredentialCancellationException(
        "16: Caller has been temporarily blocked due to too many canceled sign-in prompts."
      )
    val mappedCooldown = FirebaseCloudSyncGateway.classifyCredentialCancellation(cooldown)
    assertFalse(mappedCooldown.message!!.contains("SHA-1/SHA-256"))
    assertTrue(mappedCooldown.message!!.contains("bloqueó temporalmente"))

    val reauth =
      GetCredentialCancellationException("16: Account reauth failed for user@example.com.")
    val mappedReauth = FirebaseCloudSyncGateway.classifyCredentialCancellation(reauth)
    assertFalse(mappedReauth.message!!.contains("SHA-1/SHA-256"))
    assertFalse(mappedReauth.message!!.contains("user@example.com"))
    assertTrue(mappedReauth.message!!.contains("[correo]"))

    val tokenLeak =
      FirebaseCloudSyncGateway.sanitizeCredentialDetail(
        "16: Failure with token eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.abc123 for a@b.com"
      )
    assertFalse(tokenLeak!!.contains("eyJhbGciOiJSUzI1NiJ9"))
    assertFalse(tokenLeak.contains("a@b.com"))
    assertTrue(tokenLeak.contains("[token]"))
    assertTrue(tokenLeak.contains("[correo]"))
  }
}
