package com.example.sync

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.sebasdiamont.veyra.core.sync.FirebaseCloudSyncGateway
import org.junit.Assert.assertEquals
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
    val clientId = context.getString(R.string.default_web_client_id)
    assertTrue(clientId.isNotBlank())
    assertTrue(clientId.endsWith(".apps.googleusercontent.com"))
  }

  @Test
  fun `genuine user cancellation keeps cancellation message while Play Services SHA-1 error surfaces config guidance`() {
    val userCancelled =
      GetCredentialCancellationException("activity is cancelled by the user.")
    val mappedUserCancel = FirebaseCloudSyncGateway.classifyCredentialCancellation(userCancelled)
    assertEquals("Se canceló el inicio de sesión con Google.", mappedUserCancel.message)

    val shaMismatch =
      GetCredentialCancellationException("[28444] Developer console is not set up correctly.")
    val mappedShaError = FirebaseCloudSyncGateway.classifyCredentialCancellation(shaMismatch)
    assertTrue(mappedShaError.message!!.contains("SHA-1/SHA-256"))
  }
}
