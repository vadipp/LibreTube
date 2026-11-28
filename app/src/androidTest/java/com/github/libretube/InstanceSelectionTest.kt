package com.github.libretube

import android.content.Intent
import androidx.appcompat.app.AlertDialog
import androidx.navigation.fragment.NavHostFragment
import androidx.preference.ListPreference
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.ui.activities.SettingsActivity
import com.github.libretube.ui.dialogs.CreateCustomInstanceDialog
import com.github.libretube.ui.dialogs.SelectInstanceDialog
import com.github.libretube.ui.preferences.DataManagementSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class InstanceSelectionTest {
    @Test fun accountInstanceSelectorOpensAndAllowsAddingAnInstance() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val oldSync = PreferenceHelper.getString(PreferenceKeys.SYNC_SERVER_TYPE, "none")
        val oldApi = PreferenceHelper.getString(PreferenceKeys.AUTH_INSTANCE, "https://api.example.com/")
        try {
            PreferenceHelper.putString(PreferenceKeys.SYNC_SERVER_TYPE, "piped")
            PreferenceHelper.putString(PreferenceKeys.AUTH_INSTANCE, "https://api.example.com/")
            ActivityScenario.launch<SettingsActivity>(Intent(context, SettingsActivity::class.java)).use { scenario ->
                scenario.onActivity { activity ->
                    val navHost = activity.supportFragmentManager.findFragmentById(R.id.settings) as NavHostFragment
                    navHost.navController.navigate(R.id.action_global_instanceSettings)
                    navHost.childFragmentManager.executePendingTransactions()
                    val account = navHost.childFragmentManager.primaryNavigationFragment as DataManagementSettings

                    // Exercise the actual preference click, including argument creation before attachment.
                    account.findPreference<ListPreference>(PreferenceKeys.AUTH_INSTANCE)!!.performClick()
                    account.childFragmentManager.executePendingTransactions()
                    val selector = account.childFragmentManager.fragments.filterIsInstance<SelectInstanceDialog>().single()
                    assertTrue(selector.requireDialog().isShowing)
                    assertEquals(activity.getString(R.string.auth_instance),
                        selector.requireArguments().getString(SelectInstanceDialog.SELECT_INSTANCE_TITLE_EXTRA))
                    assertEquals("https://api.example.com/",
                        selector.requireArguments().getString(SelectInstanceDialog.SELECT_INSTANCE_CURRENT_INSTANCE_API_URL_EXTRA))

                    (selector.requireDialog() as AlertDialog).getButton(AlertDialog.BUTTON_NEUTRAL).performClick()
                }
                // AlertDialog delivers its button callback through the main-thread message queue.
                instrumentation.waitForIdleSync()
                scenario.onActivity { activity ->
                    activity.supportFragmentManager.executePendingTransactions()
                    val create = activity.supportFragmentManager.fragments.filterIsInstance<CreateCustomInstanceDialog>().single()
                    assertTrue(create.requireDialog().isShowing)
                    create.dismissNow()
                }
            }
        } finally {
            PreferenceHelper.putString(PreferenceKeys.SYNC_SERVER_TYPE, oldSync)
            PreferenceHelper.putString(PreferenceKeys.AUTH_INSTANCE, oldApi)
        }
    }
}
