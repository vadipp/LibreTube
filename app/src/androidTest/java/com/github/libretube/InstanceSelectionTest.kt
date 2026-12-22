package com.github.libretube

import android.content.Intent
import android.widget.EditText
import androidx.navigation.fragment.NavHostFragment
import androidx.preference.Preference
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.helpers.PlayerHelper
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.repo.UserDataRepositoryHelper
import com.github.libretube.enums.SyncServerType
import com.github.libretube.ui.activities.SettingsActivity
import com.github.libretube.ui.dialogs.LoginDialog
import com.github.libretube.ui.preferences.DataManagementSettings
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InstanceSelectionTest {
    @Test fun backendSettingsReplaceLegacySelectorsAndPrefillExistingDomain() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val oldApi = PreferenceHelper.getString(PreferenceKeys.AUTH_INSTANCE, "https://unconfigured.invalid/")
        val oldDomain = PreferenceHelper.getString("backend_domain", "")
        val oldSync = PreferenceHelper.getString(PreferenceKeys.SYNC_SERVER_TYPE, "none")
        val oldPlayback = PreferenceHelper.getBoolean(PreferenceKeys.PIPED_PLAYBACK, false)
        try {
            PreferenceHelper.putString(PreferenceKeys.AUTH_INSTANCE, "https://video.example.com/_piped/api/")
            PreferenceHelper.putString("backend_domain", "")
            PreferenceHelper.putString(PreferenceKeys.SYNC_SERVER_TYPE, "libretube")
            PreferenceHelper.putBoolean(PreferenceKeys.PIPED_PLAYBACK, false)
            assertTrue(PlayerHelper.usePipedPlayback)
            assertEquals(SyncServerType.PIPED, UserDataRepositoryHelper.syncServerType)
            ActivityScenario.launch<SettingsActivity>(Intent(context, SettingsActivity::class.java)).use { scenario ->
                scenario.onActivity { activity ->
                    val navHost = activity.supportFragmentManager.findFragmentById(R.id.settings) as NavHostFragment
                    navHost.navController.navigate(R.id.action_global_instanceSettings)
                    navHost.childFragmentManager.executePendingTransactions()
                    val account = navHost.childFragmentManager.primaryNavigationFragment as DataManagementSettings
                    listOf(PreferenceKeys.AUTH_INSTANCE, PreferenceKeys.SYNC_SERVER_TYPE,
                        PreferenceKeys.LOGIN_REGISTER, PreferenceKeys.LIBRETUBE_SYNC_SERVER_URL).forEach {
                        assertNull(account.findPreference<Preference>(it))
                    }
                    account.findPreference<Preference>("backend_settings")!!.performClick()
                    account.childFragmentManager.executePendingTransactions()
                    val form = account.childFragmentManager.fragments.filterIsInstance<LoginDialog>().single()
                    assertTrue(form.requireDialog().isShowing)
                    val domain = form.requireDialog().findViewById<EditText>(R.id.backend_domain)!!
                    assertEquals("video.example.com", domain.text.toString())
                    val username = form.requireDialog().findViewById<EditText>(R.id.username)!!
                    val password = form.requireDialog().findViewById<EditText>(R.id.password)!!
                    username.setText("fixture-user")
                    password.setText("fixture-password")
                    domain.setText("changed.example.com")
                    assertEquals("fixture-user", username.text.toString())
                    assertEquals("fixture-password", password.text.toString())
                    assertFalse(password.isSaveEnabled)
                    form.dismissNow()
                }
            }
        } finally {
            PreferenceHelper.putString(PreferenceKeys.AUTH_INSTANCE, oldApi)
            PreferenceHelper.putString("backend_domain", oldDomain)
            PreferenceHelper.putString(PreferenceKeys.SYNC_SERVER_TYPE, oldSync)
            PreferenceHelper.putBoolean(PreferenceKeys.PIPED_PLAYBACK, oldPlayback)
        }
    }
}
