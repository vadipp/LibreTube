package com.github.libretube.ui.preferences

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import androidx.preference.Preference
import com.github.libretube.R
import com.github.libretube.constants.PreferenceKeys
import com.github.libretube.db.DatabaseHolder.Database
import com.github.libretube.helpers.PreferenceHelper
import com.github.libretube.ui.base.BasePreferenceFragment
import com.github.libretube.ui.dialogs.LoginDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DataManagementSettings : BasePreferenceFragment() {
    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        setPreferencesFromResource(R.xml.account_settings, rootKey)
        findPreference<Preference>("backend_settings")!!.apply {
            summary = PreferenceHelper.getString("backend_domain", "").ifBlank {
                PreferenceHelper.getString(PreferenceKeys.AUTH_INSTANCE, "")
                    .takeUnless { it.contains("kavin.rocks") || it.contains("unconfigured.invalid") }
            }
            setOnPreferenceClickListener {
                LoginDialog().show(childFragmentManager, LoginDialog::class.java.name)
                true
            }
        }
        findPreference<Preference>(PreferenceKeys.SEARCH_HISTORY_TOGGLE)?.onPreferenceChangeListener = { _, value ->
            if (value == false) lifecycleScope.launch(Dispatchers.IO) { Database.searchHistoryDao().deleteAll() }
            true
        }
    }

    companion object {
        const val INSTANCE_DIALOG_REQUEST_KEY = "instance_dialog_request_key"
    }
}
